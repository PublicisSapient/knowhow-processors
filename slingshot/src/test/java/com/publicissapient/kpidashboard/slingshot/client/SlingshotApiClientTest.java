package com.publicissapient.kpidashboard.slingshot.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.ConnectException;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.reactive.MockClientHttpRequest;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import com.fasterxml.jackson.databind.JsonNode;
import com.publicissapient.kpidashboard.slingshot.exception.SlingshotException;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotProjectDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskRunDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotWorkflowDto;
import com.publicissapient.kpidashboard.slingshot.support.SlingshotFixtures;
import com.publicissapient.kpidashboard.slingshot.support.StubClientHttpConnector;

@DisplayName("SlingshotApiClient Tests")
class SlingshotApiClientTest {

	private static final String BASE_URL = "https://slingshot.test/api/v1";
	private static final String PAT = "pat-secret-123";
	private static final int PAGE_SIZE = 2;

	private StubClientHttpConnector connector;

	@BeforeEach
	void setUp() {
		connector = new StubClientHttpConnector();
	}

	private SlingshotApiClient client(Duration timeout, int maxRetries) {
		WebClient webClient = WebClient.builder().baseUrl(BASE_URL).clientConnector(connector).build();
		return new SlingshotApiClient(webClient, timeout, maxRetries, PAGE_SIZE);
	}

	private SlingshotApiClient client(int maxRetries) {
		return client(Duration.ofSeconds(5), maxRetries);
	}

	@Test
	@DisplayName("Should map the project payload and authenticate with the token as a bearer header")
	void getProject_ValidResponse_MapsPayloadAndSendsBearerToken() {
		connector.respond(HttpStatus.OK, SlingshotFixtures.resource("project.json"));

		SlingshotProjectDto project = client(0).getProject(PAT, "project-1");

		assertEquals("project-1", project.getId());
		assertEquals("client-1", project.getClientId());
		assertEquals("knowhow-test", project.getName());
		assertEquals("", project.getDescription());
		assertEquals("https://github.com/PublicisSapient/knowhow-auth-api.git", project.getGitUrl());
		assertEquals("credential-1", project.getCredentialId());
		assertEquals("user-1", project.getCreatedBy());
		assertEquals(Instant.parse("2026-12-08T07:02:09.633Z"), project.getCreatedAt());
		assertEquals(Instant.parse("2026-12-08T07:08:30.611Z"), project.getUpdatedAt());
		assertNull(project.getTasksSyncedAt());
		assertEquals(Boolean.FALSE, project.getSyncLocked());
		assertNull(project.getIssueLabels());
		assertEquals("user", project.getDisplayData().getType());
		assertEquals("slingshot", project.getDisplayData().getCategory());
		assertTrue(project.getDisplayData().getTags().isEmpty());

		MockClientHttpRequest request = connector.requests().get(0);
		assertEquals(HttpMethod.GET, request.getMethod());
		assertEquals(URI.create(BASE_URL + "/projects/project-1"), request.getURI());
		assertEquals("Bearer " + PAT, request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION));
		assertEquals(List.of(MediaType.APPLICATION_JSON), request.getHeaders().getAccept());
	}

	@Test
	@DisplayName("Should map every task of a project, including its schedule")
	void getProjectTasks_ValidResponse_MapsTasks() {
		connector.respond(HttpStatus.OK, SlingshotFixtures.resource("tasks.json"));

		List<SlingshotTaskDto> tasks = client(0).getProjectTasks(PAT, "project-1");

		assertEquals(
				URI.create(BASE_URL + "/projects/project-1/tasks"), connector.requests().get(0).getURI());
		assertEquals(2, tasks.size());

		SlingshotTaskDto defaultTask = tasks.get(0);
		assertEquals("task-default", defaultTask.getId());
		assertEquals("Default", defaultTask.getName());
		assertEquals("main", defaultTask.getSourceBranch());
		assertEquals(Boolean.FALSE, defaultTask.getInteractive());
		assertNull(defaultTask.getPriority());
		assertNull(defaultTask.getSchedule());
		assertTrue(defaultTask.getAdditionalData().isEmpty());

		SlingshotTaskDto scheduledTask = tasks.get(1);
		assertEquals("task-solid-check", scheduledTask.getId());
		assertEquals("client-1", scheduledTask.getClientId());
		assertEquals("project-1", scheduledTask.getProjectId());
		assertEquals("user-1", scheduledTask.getCreatedBy());
		assertEquals(Instant.parse("2026-12-08T07:07:16.860Z"), scheduledTask.getCreatedAt());
		assertEquals(Instant.parse("2026-12-08T07:09:06.263Z"), scheduledTask.getUpdatedAt());
		assertEquals(Map.of("defaultWorkflow", "workflow-1"), scheduledTask.getAdditionalData());
		assertEquals("00 09 1 * *", scheduledTask.getSchedule().getCron());
		assertEquals(Boolean.TRUE, scheduledTask.getSchedule().getEnabled());
		assertEquals("UTC", scheduledTask.getSchedule().getTimezone());
		assertEquals("client-project-1", scheduledTask.getSchedule().getClientProjectId());
	}

	@Test
	@DisplayName("Should map task runs and drop the execution metadata, including its access token")
	void getTaskRuns_ValidResponse_MapsRunsWithoutExecutionMetadata() {
		connector.respond(HttpStatus.OK, SlingshotFixtures.resource("runs.json"));

		List<SlingshotTaskRunDto> runs = client(0).getTaskRuns(PAT, "task-solid-check");

		URI requestUri = connector.requests().get(0).getURI();
		assertEquals("/api/v1/tasks/task-solid-check/runs", requestUri.getPath());
		assertTrue(requestUri.getQuery().contains("limit=2"));
		assertTrue(requestUri.getQuery().contains("offset=0"));
		assertTrue(requestUri.getQuery().contains("fields=id,taskId,projectId"));
		assertEquals(1, runs.size());
		SlingshotTaskRunDto run = runs.get(0);
		assertEquals("run-1", run.getId());
		assertEquals("task-solid-check", run.getTaskId());
		assertEquals("project-1", run.getProjectId());
		assertEquals("Tuesday, December 8, 2026 at 12:39 PM", run.getRunName());
		assertEquals("completed", run.getStatus());
		assertEquals("user-1", run.getStartedBy());
		assertEquals(Instant.parse("2026-12-08T07:09:28.813Z"), run.getStartedAt());
		assertEquals(Instant.parse("2026-12-08T07:10:05.704Z"), run.getFinishedAt());
		assertEquals(Instant.parse("2026-12-23T07:09:28.811Z"), run.getExpiry());
		assertEquals(Instant.parse("2026-12-08T07:09:28.812Z"), run.getCreatedAt());
		assertEquals(Instant.parse("2026-12-08T07:10:05.783Z"), run.getUpdatedAt());
		assertNull(run.getSummary());
		assertNull(run.getCommit());
		assertNull(run.getBranchName());
		assertFalse(run.toString().contains("dummy-access-token"));
	}

	@Test
	@DisplayName("Should read the run list page by page until the API reports no more")
	void getTaskRuns_PagedResponse_ReadsEveryPage() {
		connector
				.respond(
						HttpStatus.OK,
						"{\"data\": [{\"id\": \"run-1\"}, {\"id\": \"run-2\"}],"
								+ " \"pagination\": {\"limit\": 2, \"offset\": 0, \"total\": 3, \"hasMore\": true}}")
				.respond(
						HttpStatus.OK,
						"{\"data\": [{\"id\": \"run-3\", \"overrides\": {\"workflow\": \"workflow-1\"}}],"
								+ " \"pagination\": {\"limit\": 2, \"offset\": 2, \"total\": 3, \"hasMore\": false}}");

		List<SlingshotTaskRunDto> runs = client(0).getTaskRuns(PAT, "task-1");

		assertEquals(
				List.of("run-1", "run-2", "run-3"), runs.stream().map(SlingshotTaskRunDto::getId).toList());
		assertEquals("workflow-1", runs.get(2).workflowId());
		assertEquals(2, connector.requests().size());
		assertTrue(connector.requests().get(0).getURI().getQuery().contains("offset=0"));
		assertTrue(connector.requests().get(1).getURI().getQuery().contains("offset=2"));
	}

	@Test
	@DisplayName(
			"Should stop paging when a page comes back empty, even if the API says there is more")
	void getTaskRuns_EmptyPageWithMore_StopsPaging() {
		connector.respond(HttpStatus.OK, "{\"data\": [], \"pagination\": {\"hasMore\": true}}");

		assertTrue(client(0).getTaskRuns(PAT, "task-1").isEmpty());
		assertEquals(1, connector.requests().size());
	}

	@Test
	@DisplayName("Should map a single task fetched by id")
	void getTask_ValidResponse_MapsTask() {
		connector.respond(
				HttpStatus.OK,
				"{\"id\": \"task-1\", \"name\": \"Default\", \"projectId\": \"project-1\","
						+ " \"additionalData\": {\"defaultWorkflow\": \"workflow-1\"}}");

		SlingshotTaskDto task = client(0).getTask(PAT, "task-1");

		assertEquals(URI.create(BASE_URL + "/tasks/task-1"), connector.requests().get(0).getURI());
		assertEquals("task-1", task.getId());
		assertEquals("workflow-1", task.defaultWorkflowId());
	}

	@Test
	@DisplayName("Should list the Slingshot workflows with name, version and dates")
	void getWorkflows_ValidResponse_MapsWorkflows() {
		connector.respond(
				HttpStatus.OK,
				"[{\"id\": \"workflow-1\", \"name\": \"Flow\", \"version\": 4, \"created_by\": \"user-1\","
						+ " \"created_at\": \"2026-12-02T14:30:59.789Z\", \"updated_at\": \"2026-12-02T14:48:16.523Z\"}]");

		List<SlingshotWorkflowDto> workflows = client(0).getWorkflows(PAT);

		URI requestUri = connector.requests().get(0).getURI();
		assertEquals("/api/v1/workflows", requestUri.getPath());
		assertTrue(requestUri.getQuery().contains("category=slingshot"));
		assertEquals(1, workflows.size());
		assertEquals("Flow", workflows.get(0).getName());
		assertEquals(4, workflows.get(0).getVersion());
		assertEquals("user-1", workflows.get(0).getCreatedBy());
		assertEquals(Instant.parse("2026-12-02T14:30:59.789Z"), workflows.get(0).getCreatedAt());
	}

	@Test
	@DisplayName("Should map a workflow with its distinct node types")
	void getWorkflow_ValidResponse_MapsNodeTypes() {
		connector.respond(
				HttpStatus.OK,
				"{\"id\": \"workflow-1\", \"name\": \"Flow\", \"nodes\": ["
						+ "{\"id\": \"d1\", \"type\": \"control-start\", \"data\": {\"label\": \"start\"}},"
						+ "{\"id\": \"n1\", \"type\": \"llm\"}, {\"id\": \"n2\", \"type\": \"llm\"},"
						+ "{\"id\": \"d2\", \"type\": \"control-end\"}]}");

		SlingshotWorkflowDto workflow = client(0).getWorkflow(PAT, "workflow-1");

		assertEquals(
				URI.create(BASE_URL + "/workflows/workflow-1"), connector.requests().get(0).getURI());
		assertEquals(List.of("control-start", "llm", "control-end"), workflow.nodeTypesFromNodes());
	}

	@Test
	@DisplayName("Should return the run detail document as a tree")
	void getRunDetail_ValidResponse_ReturnsDocument() {
		connector.respond(HttpStatus.OK, "{\"id\": \"run-1\", \"status\": \"completed\"}");

		JsonNode run = client(0).getRunDetail(PAT, "run-1");

		assertEquals(URI.create(BASE_URL + "/runs/run-1"), connector.requests().get(0).getURI());
		assertEquals("completed", run.path("status").asText());
	}

	@Test
	@DisplayName("Should fail when the run detail, task or workflow endpoint returns no body")
	void getRunDetailTaskAndWorkflow_EmptyBody_ThrowSlingshotException() {
		connector.respond(HttpStatus.OK);
		SlingshotApiClient client = client(0);

		assertThrows(SlingshotException.class, () -> client.getRunDetail(PAT, "run-1"));
		assertThrows(SlingshotException.class, () -> client.getTask(PAT, "task-1"));
		assertThrows(SlingshotException.class, () -> client.getWorkflow(PAT, "workflow-1"));
	}

	@Test
	@DisplayName("Should fail when the project endpoint returns no body")
	void getProject_EmptyBody_ThrowsSlingshotException() {
		connector.respond(HttpStatus.OK);
		SlingshotApiClient client = client(0);

		SlingshotException ex =
				assertThrows(SlingshotException.class, () -> client.getProject(PAT, "project-1"));

		assertEquals("Empty response for slingshot project project-1", ex.getMessage());
	}

	@Test
	@DisplayName("Should return empty lists when the tasks and runs endpoints return no body")
	void getProjectTasksAndTaskRuns_EmptyBody_ReturnEmptyLists() {
		connector.respond(HttpStatus.OK);
		SlingshotApiClient client = client(0);

		assertTrue(client.getProjectTasks(PAT, "project-1").isEmpty());
		assertTrue(client.getTaskRuns(PAT, "task-1").isEmpty());
	}

	@ParameterizedTest(name = "HTTP {0}")
	@EnumSource(
			value = HttpStatus.class,
			names = {"SERVICE_UNAVAILABLE", "TOO_MANY_REQUESTS"})
	@DisplayName("Should retry server errors and rate limiting, then return the response")
	void getProject_TransientStatusThenSuccess_RetriesAndReturnsProject(HttpStatus transientStatus) {
		connector
				.respond(transientStatus)
				.respond(HttpStatus.OK, SlingshotFixtures.resource("project.json"));

		SlingshotProjectDto project = client(1).getProject(PAT, "project-1");

		assertEquals("knowhow-test", project.getName());
		assertEquals(2, connector.requests().size());
	}

	@Test
	@DisplayName("Should retry when the connection fails")
	void getProject_ConnectionErrorThenSuccess_RetriesAndReturnsProject() {
		connector
				.fail(new ConnectException("Connection refused"))
				.respond(HttpStatus.OK, SlingshotFixtures.resource("project.json"));

		SlingshotProjectDto project = client(1).getProject(PAT, "project-1");

		assertEquals("project-1", project.getId());
		assertEquals(2, connector.requests().size());
	}

	@Test
	@DisplayName("Should fail fast on client errors, without retrying or leaking the token")
	void getTaskRuns_ClientError_FailsWithoutRetry() {
		connector.respond(HttpStatus.FORBIDDEN);
		SlingshotApiClient client = client(3);

		SlingshotException ex =
				assertThrows(SlingshotException.class, () -> client.getTaskRuns(PAT, "task-1"));

		assertEquals("GET /tasks/task-1/runs failed: HTTP 403", ex.getMessage());
		assertInstanceOf(WebClientResponseException.class, ex.getCause());
		assertFalse(ex.getMessage().contains(PAT));
		assertEquals(1, connector.requests().size());
	}

	@Test
	@DisplayName("Should fail without retrying when the response body is not valid JSON")
	void getProject_MalformedJson_FailsWithoutRetry() {
		connector.respond(HttpStatus.OK, "{\"id\": \"project-1\", \"name\": ");
		SlingshotApiClient client = client(3);

		SlingshotException ex =
				assertThrows(SlingshotException.class, () -> client.getProject(PAT, "project-1"));

		assertEquals("GET /projects/project-1 failed: DecodingException", ex.getMessage());
		assertEquals(1, connector.requests().size());
	}

	@Test
	@DisplayName("Should give up once the configured retries are exhausted")
	void getProjectTasks_ServerErrorPersists_ThrowsAfterRetries() {
		connector.respond(HttpStatus.INTERNAL_SERVER_ERROR);
		SlingshotApiClient client = client(1);

		SlingshotException ex =
				assertThrows(SlingshotException.class, () -> client.getProjectTasks(PAT, "project-1"));

		assertEquals("GET /projects/project-1/tasks failed: HTTP 500", ex.getMessage());
		assertEquals(2, connector.requests().size());
	}

	@Test
	@DisplayName("Should time out a response that never arrives")
	void getProject_NoResponse_ThrowsTimeout() {
		connector.hang();
		SlingshotApiClient client = client(Duration.ofMillis(50), 0);

		SlingshotException ex =
				assertThrows(SlingshotException.class, () -> client.getProject(PAT, "project-1"));

		assertEquals("GET /projects/project-1 failed: TimeoutException", ex.getMessage());
		assertInstanceOf(TimeoutException.class, ex.getCause());
	}
}
