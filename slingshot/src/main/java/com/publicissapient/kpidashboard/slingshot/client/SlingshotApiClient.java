package com.publicissapient.kpidashboard.slingshot.client;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import com.publicissapient.kpidashboard.slingshot.exception.SlingshotException;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotProjectDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskRunDto;

import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

/** Blocking wrapper around the Slingshot (SAVE) REST API. All failures surface as {@link SlingshotException}. */
@Component
public class SlingshotApiClient {

	private static final String PROJECT_URI = "/projects/{projectId}";
	private static final String PROJECT_TASKS_URI = "/projects/{projectId}/tasks";
	private static final String TASK_RUNS_URI = "/tasks/{taskId}/runs";

	private static final ParameterizedTypeReference<List<SlingshotTaskDto>> TASK_LIST_TYPE =
			new ParameterizedTypeReference<>() {};
	private static final ParameterizedTypeReference<List<SlingshotTaskRunDto>> TASK_RUN_LIST_TYPE =
			new ParameterizedTypeReference<>() {};

	private final WebClient webClient;
	private final Duration timeout;
	private final int maxRetries;

	public SlingshotApiClient(@Qualifier("slingshotWebClient") WebClient webClient,
			@Value("${slingshot.timeout:30s}") Duration timeout, @Value("${slingshot.maxRetries:3}") int maxRetries) {
		this.webClient = webClient;
		this.timeout = timeout;
		this.maxRetries = maxRetries;
	}

	public SlingshotProjectDto getProject(String pat, String projectId) {
		SlingshotProjectDto project = get(pat, PROJECT_URI, projectId,
				spec -> spec.bodyToMono(SlingshotProjectDto.class));
		if (project == null) {
			throw new SlingshotException("Empty response for slingshot project " + projectId);
		}
		return project;
	}

	public List<SlingshotTaskDto> getProjectTasks(String pat, String projectId) {
		List<SlingshotTaskDto> tasks = get(pat, PROJECT_TASKS_URI, projectId, spec -> spec.bodyToMono(TASK_LIST_TYPE));
		return tasks == null ? List.of() : tasks;
	}

	public List<SlingshotTaskRunDto> getTaskRuns(String pat, String taskId) {
		List<SlingshotTaskRunDto> runs = get(pat, TASK_RUNS_URI, taskId, spec -> spec.bodyToMono(TASK_RUN_LIST_TYPE));
		return runs == null ? List.of() : runs;
	}

	private <T> T get(String pat, String uriTemplate, String uriVariable,
			Function<WebClient.ResponseSpec, Mono<T>> bodyExtractor) {
		Mono<T> response = bodyExtractor.apply(webClient.get().uri(uriTemplate, uriVariable)
				.accept(MediaType.APPLICATION_JSON).headers(headers -> headers.setBearerAuth(pat)).retrieve());
		return response.timeout(timeout)
				.retryWhen(Retry.backoff(maxRetries, Duration.ofSeconds(1)).filter(SlingshotApiClient::isRetryable)
						.onRetryExhaustedThrow((spec, signal) -> signal.failure()))
				.onErrorMap(ex -> new SlingshotException(
						"GET " + uriTemplate.replaceFirst("\\{\\w+}", uriVariable) + " failed: " + describe(ex), ex))
				.block();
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
