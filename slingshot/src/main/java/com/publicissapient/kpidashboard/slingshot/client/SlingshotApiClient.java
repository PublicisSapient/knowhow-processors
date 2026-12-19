package com.publicissapient.kpidashboard.slingshot.client;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import java.util.regex.Matcher;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.publicissapient.kpidashboard.slingshot.exception.SlingshotException;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotProjectDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskRunDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotWorkflowDto;

import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

/**
 * Blocking wrapper around the Slingshot (SAVE) REST API. All failures surface as {@link
 * SlingshotException}.
 */
@Component
public class SlingshotApiClient {

	private static final String PROJECT_URI = "/projects/{projectId}";
	private static final String PROJECT_TASKS_URI = "/projects/{projectId}/tasks";
	private static final String TASK_URI = "/tasks/{taskId}";
	private static final String WORKFLOWS_URI = "/workflows?category=slingshot&fields={fields}";
	private static final String WORKFLOW_URI = "/workflows/{workflowId}";
	private static final String RUN_URI = "/runs/{runId}";
	// the run list is paged and the full run document is heavy, so only the needed columns are asked
	// for
	private static final String TASK_RUNS_URI =
			"/tasks/{taskId}/runs?fields={fields}&limit={limit}&offset={offset}";

	private static final String RUN_FIELDS =
			"id,taskId,projectId,runName,status,startedBy,startedAt,finishedAt,"
					+ "createdAt,updatedAt,summary,commit,branchName,overrides";
	private static final String WORKFLOW_FIELDS =
			"id,name,description,version,created_by,created_at,updated_at";

	// guards against an API that keeps answering hasMore for every offset
	private static final int MAX_PAGES = 1000;

	private static final ParameterizedTypeReference<List<SlingshotTaskDto>> TASK_LIST_TYPE =
			new ParameterizedTypeReference<>() {};
	private static final ParameterizedTypeReference<List<SlingshotWorkflowDto>> WORKFLOW_LIST_TYPE =
			new ParameterizedTypeReference<>() {};
	private static final TypeReference<List<SlingshotTaskRunDto>> TASK_RUN_LIST_TYPE =
			new TypeReference<>() {};

	private static final ObjectMapper MAPPER =
			new ObjectMapper()
					.registerModule(new JavaTimeModule())
					.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

	private final WebClient webClient;
	private final Duration timeout;
	private final int maxRetries;
	private final int pageSize;

	public SlingshotApiClient(
			@Qualifier("slingshotWebClient") WebClient webClient,
			@Value("${slingshot.timeout:30s}") Duration timeout,
			@Value("${slingshot.maxRetries:3}") int maxRetries,
			@Value("${slingshot.pageSize:100}") int pageSize) {
		this.webClient = webClient;
		this.timeout = timeout;
		this.maxRetries = maxRetries;
		this.pageSize = pageSize;
	}

	public SlingshotProjectDto getProject(String pat, String projectId) {
		SlingshotProjectDto project =
				get(pat, PROJECT_URI, spec -> spec.bodyToMono(SlingshotProjectDto.class), projectId);
		if (project == null) {
			throw new SlingshotException("Empty response for slingshot project " + projectId);
		}
		return project;
	}

	public List<SlingshotTaskDto> getProjectTasks(String pat, String projectId) {
		List<SlingshotTaskDto> tasks =
				get(pat, PROJECT_TASKS_URI, spec -> spec.bodyToMono(TASK_LIST_TYPE), projectId);
		return tasks == null ? List.of() : tasks;
	}

	public SlingshotTaskDto getTask(String pat, String taskId) {
		SlingshotTaskDto task =
				get(pat, TASK_URI, spec -> spec.bodyToMono(SlingshotTaskDto.class), taskId);
		if (task == null) {
			throw new SlingshotException("Empty response for slingshot task " + taskId);
		}
		return task;
	}

	/** All runs of a task. The run list is paged, so pages are read until the API reports no more. */
	public List<SlingshotTaskRunDto> getTaskRuns(String pat, String taskId) {
		List<SlingshotTaskRunDto> runs = new ArrayList<>();
		int offset = 0;
		for (int page = 0; page < MAX_PAGES; page++) {
			JsonNode body =
					get(
							pat,
							TASK_RUNS_URI,
							spec -> spec.bodyToMono(JsonNode.class),
							taskId,
							RUN_FIELDS,
							pageSize,
							offset);
			if (body == null) {
				break;
			}
			// the API answers with {data, pagination}; a plain array is accepted too
			JsonNode data = body.isArray() ? body : body.path("data");
			runs.addAll(MAPPER.convertValue(data, TASK_RUN_LIST_TYPE));
			boolean hasMore = body.path("pagination").path("hasMore").asBoolean(false);
			if (!hasMore || data.isEmpty()) {
				break;
			}
			offset += pageSize;
		}
		return runs;
	}

	/** Workflows of the Slingshot category: name, version and dates, without the node definitions. */
	public List<SlingshotWorkflowDto> getWorkflows(String pat) {
		List<SlingshotWorkflowDto> workflows =
				get(pat, WORKFLOWS_URI, spec -> spec.bodyToMono(WORKFLOW_LIST_TYPE), WORKFLOW_FIELDS);
		return workflows == null ? List.of() : workflows;
	}

	/** One workflow including its nodes. */
	public SlingshotWorkflowDto getWorkflow(String pat, String workflowId) {
		SlingshotWorkflowDto workflow =
				get(pat, WORKFLOW_URI, spec -> spec.bodyToMono(SlingshotWorkflowDto.class), workflowId);
		if (workflow == null) {
			throw new SlingshotException("Empty response for slingshot workflow " + workflowId);
		}
		return workflow;
	}

	/**
	 * Full run document (private, undocumented endpoint). Returned as a tree because only token and
	 * cost usage is read from it, and it also holds an access token that must never be mapped or
	 * logged.
	 */
	public JsonNode getRunDetail(String pat, String runId) {
		JsonNode run = get(pat, RUN_URI, spec -> spec.bodyToMono(JsonNode.class), runId);
		if (run == null) {
			throw new SlingshotException("Empty response for slingshot run " + runId);
		}
		return run;
	}

	private <T> T get(
			String pat,
			String uriTemplate,
			Function<WebClient.ResponseSpec, Mono<T>> bodyExtractor,
			Object... uriVariables) {
		Mono<T> response =
				bodyExtractor.apply(
						webClient
								.get()
								.uri(uriTemplate, uriVariables)
								.accept(MediaType.APPLICATION_JSON)
								.headers(headers -> headers.setBearerAuth(pat))
								.retrieve());
		return response
				.timeout(timeout)
				.retryWhen(
						Retry.backoff(maxRetries, Duration.ofSeconds(1))
								.filter(SlingshotApiClient::isRetryable)
								.onRetryExhaustedThrow((spec, signal) -> signal.failure()))
				.onErrorMap(
						ex ->
								new SlingshotException(
										"GET "
												+ describeRequest(uriTemplate, uriVariables)
												+ " failed: "
												+ describe(ex),
										ex))
				.block();
	}

	/** Request path for messages: no query string, and the first path variable filled in. */
	private static String describeRequest(String uriTemplate, Object[] uriVariables) {
		int query = uriTemplate.indexOf('?');
		String path = query < 0 ? uriTemplate : uriTemplate.substring(0, query);
		if (uriVariables.length == 0) {
			return path;
		}
		return path.replaceFirst("\\{\\w+}", Matcher.quoteReplacement(String.valueOf(uriVariables[0])));
	}

	private static boolean isRetryable(Throwable throwable) {
		if (throwable instanceof WebClientResponseException ex) {
			return ex.getStatusCode().is5xxServerError() || ex.getStatusCode().value() == 429;
		}
		return throwable instanceof WebClientRequestException || throwable instanceof TimeoutException;
	}

	private static String describe(Throwable throwable) {
		if (throwable instanceof WebClientResponseException ex) {
			return "HTTP " + ex.getStatusCode().value();
		}
		return throwable.getClass().getSimpleName();
	}
}
