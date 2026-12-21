package com.publicissapient.kpidashboard.slingshot.service;

import static com.publicissapient.kpidashboard.slingshot.support.SlingshotFixtures.projectDto;
import static com.publicissapient.kpidashboard.slingshot.support.SlingshotFixtures.taskDto;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.publicissapient.kpidashboard.common.model.processortool.ProcessorToolConnection;
import com.publicissapient.kpidashboard.common.model.slingshot.SlingshotTaskRun;
import com.publicissapient.kpidashboard.common.repository.slingshot.SlingshotTaskRunRepository;
import com.publicissapient.kpidashboard.common.service.AesEncryptionService;
import com.publicissapient.kpidashboard.slingshot.client.SlingshotApiClient;
import com.publicissapient.kpidashboard.slingshot.exception.SlingshotException;
import com.publicissapient.kpidashboard.slingshot.model.SlingshotProjectSnapshot;
import com.publicissapient.kpidashboard.slingshot.model.SlingshotRunUsage;
import com.publicissapient.kpidashboard.slingshot.model.SlingshotTaskSnapshot;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotProjectDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskRunDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotWorkflowDto;
import com.publicissapient.kpidashboard.slingshot.support.SlingshotFixtures;

@ExtendWith(MockitoExtension.class)
@DisplayName("SlingshotProjectDataService Tests")
class SlingshotProjectDataServiceTest {

	private static final String AES_KEY = "test-aes-key";
	private static final String ENCRYPTED_TOKEN = "encrypted-token";
	private static final String TOKEN = "plain-token";

	private static final String RUN_DETAIL =
			"""
			{"exec_metadata": {"allOutputs": {"wf-run": {"LLM": {"data": {"fullResponse": {
			"model": "gpt-5-2025-08-07",
			"usage": {"total_tokens": 914, "prompt_tokens": 22, "completion_tokens": 892,
			"completion_tokens_details": {"reasoning_tokens": 640}, "cost": {"totalCost": 0.008589}}}}}}}}}
			""";

	@Mock private SlingshotApiClient slingshotApiClient;
	@Mock private SlingshotTaskRunRepository slingshotTaskRunRepository;
	@Mock private AesEncryptionService aesEncryptionService;

	private final ObjectId basicProjectConfigId = new ObjectId();
	private final ProcessorToolConnection toolConnection =
			SlingshotFixtures.toolConfig(basicProjectConfigId, new ObjectId(), "project-1");

	private SlingshotProjectDataService service;

	@BeforeEach
	void setUp() {
		service = serviceWithRunDetail(true);
	}

	private SlingshotProjectDataService serviceWithRunDetail(boolean runDetailEnabled) {
		return new SlingshotProjectDataService(
				slingshotApiClient,
				slingshotTaskRunRepository,
				aesEncryptionService,
				AES_KEY,
				runDetailEnabled);
	}

	private void givenDecryptableToken() {
		toolConnection.setPassword(ENCRYPTED_TOKEN);
		when(aesEncryptionService.decrypt(ENCRYPTED_TOKEN, AES_KEY)).thenReturn(TOKEN);
	}

	private void givenProjectWithTasks(SlingshotTaskDto... tasks) {
		when(slingshotApiClient.getProject(TOKEN, "project-1"))
				.thenReturn(projectDto("project-1", "knowhow-test"));
		when(slingshotApiClient.getProjectTasks(TOKEN, "project-1")).thenReturn(List.of(tasks));
	}

	private static JsonNode json(String text) {
		try {
			return new ObjectMapper().readTree(text);
		} catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

	@Test
	@DisplayName("Should fetch the project, its tasks and each task's runs with the decrypted token")
	void fetchProjectData_ValidConnection_ReturnsSnapshot() {
		givenDecryptableToken();
		SlingshotProjectDto project = projectDto("project-1", "knowhow-test");
		SlingshotTaskDto defaultTask = taskDto("task-1", "Default");
		SlingshotTaskDto solidCheck = taskDto("task-2", "Solid check");
		SlingshotTaskRunDto run =
				SlingshotTaskRunDto.builder().id("run-1").taskId("task-1").projectId("project-1").build();
		when(slingshotApiClient.getProject(TOKEN, "project-1")).thenReturn(project);
		when(slingshotApiClient.getProjectTasks(TOKEN, "project-1"))
				.thenReturn(List.of(defaultTask, solidCheck));
		when(slingshotApiClient.getTaskRuns(TOKEN, "task-1")).thenReturn(List.of(run));
		when(slingshotApiClient.getTaskRuns(TOKEN, "task-2")).thenReturn(List.of());

		SlingshotProjectSnapshot snapshot = service.fetchProjectData(toolConnection);

		assertEquals(basicProjectConfigId, snapshot.basicProjectConfigId());
		assertEquals(toolConnection.getId(), snapshot.projectToolConfigId());
		assertSame(project, snapshot.project());
		assertEquals(
				List.of(
						new SlingshotTaskSnapshot(defaultTask, List.of(run)),
						new SlingshotTaskSnapshot(solidCheck, List.of())),
				snapshot.tasks());
		assertEquals(List.of(), snapshot.workflows());
	}

	@Test
	@DisplayName(
			"Should fill in the project on tasks and the task and project on runs when the API omits them")
	void fetchProjectData_MissingParentIds_AreFilledIn() {
		givenDecryptableToken();
		SlingshotTaskDto task = taskDto("task-1", "Default");
		SlingshotTaskRunDto run = SlingshotTaskRunDto.builder().id("run-1").build();
		givenProjectWithTasks(task);
		when(slingshotApiClient.getTaskRuns(TOKEN, "task-1")).thenReturn(List.of(run));

		SlingshotProjectSnapshot snapshot = service.fetchProjectData(toolConnection);

		assertEquals("project-1", snapshot.tasks().get(0).task().getProjectId());
		SlingshotTaskRunDto fetchedRun = snapshot.tasks().get(0).runs().get(0);
		assertEquals("task-1", fetchedRun.getTaskId());
		assertEquals("project-1", fetchedRun.getProjectId());
	}

	@Test
	@DisplayName("Should ignore tasks without an id instead of requesting their runs")
	void fetchProjectData_TasksWithoutId_AreIgnored() {
		givenDecryptableToken();
		SlingshotTaskDto task = taskDto("task-1", "Default");
		givenProjectWithTasks(taskDto(null, "no id"), taskDto(" ", "blank id"), task);
		when(slingshotApiClient.getTaskRuns(TOKEN, "task-1")).thenReturn(List.of());

		SlingshotProjectSnapshot snapshot = service.fetchProjectData(toolConnection);

		assertEquals(List.of(new SlingshotTaskSnapshot(task, List.of())), snapshot.tasks());
		verify(slingshotApiClient).getProject(TOKEN, "project-1");
		verify(slingshotApiClient).getProjectTasks(TOKEN, "project-1");
		verify(slingshotApiClient).getTaskRuns(TOKEN, "task-1");
		verifyNoMoreInteractions(slingshotApiClient);
	}

	@Test
	@DisplayName("Should leave out runs without an id, since they cannot be matched to a stored run")
	void fetchProjectData_RunsWithoutId_AreLeftOut() {
		givenDecryptableToken();
		SlingshotTaskDto task = taskDto("task-1", "Default");
		SlingshotTaskRunDto run =
				SlingshotTaskRunDto.builder().id("run-1").taskId("task-1").projectId("project-1").build();
		givenProjectWithTasks(task);
		when(slingshotApiClient.getTaskRuns(TOKEN, "task-1"))
				.thenReturn(
						List.of(new SlingshotTaskRunDto(), SlingshotTaskRunDto.builder().id(" ").build(), run));

		SlingshotProjectSnapshot snapshot = service.fetchProjectData(toolConnection);

		assertEquals(List.of(new SlingshotTaskSnapshot(task, List.of(run))), snapshot.tasks());
	}

	@Test
	@DisplayName(
			"Should fetch each workflow used by a task or run once, with its name and node types")
	void fetchProjectData_WorkflowsUsed_AreFetchedWithNodeTypes() {
		givenDecryptableToken();
		SlingshotTaskDto task = taskDto("task-1", "Default");
		task.setAdditionalData(Map.of("defaultWorkflow", "workflow-1"));
		SlingshotTaskRunDto run = SlingshotTaskRunDto.builder().id("run-1").status("running").build();
		run.setOverrides(Map.of("workflow", "workflow-2"));
		givenProjectWithTasks(task);
		when(slingshotApiClient.getTaskRuns(TOKEN, "task-1")).thenReturn(List.of(run));
		SlingshotWorkflowDto listedOne =
				SlingshotWorkflowDto.builder().id("workflow-1").name("One").version(3).build();
		SlingshotWorkflowDto listedTwo =
				SlingshotWorkflowDto.builder().id("workflow-2").name("Two").version(1).build();
		SlingshotWorkflowDto unused =
				SlingshotWorkflowDto.builder().id("workflow-9").name("Unused").build();
		when(slingshotApiClient.getWorkflows(TOKEN)).thenReturn(List.of(listedOne, listedTwo, unused));
		when(slingshotApiClient.getWorkflow(TOKEN, "workflow-1"))
				.thenReturn(detailWithNodes("workflow-1", "control-start", "llm", "llm", "control-end"));
		when(slingshotApiClient.getWorkflow(TOKEN, "workflow-2"))
				.thenReturn(detailWithNodes("workflow-2", "control-start", "control-end"));

		SlingshotProjectSnapshot snapshot = service.fetchProjectData(toolConnection);

		assertEquals(
				List.of("workflow-1", "workflow-2"),
				snapshot.workflows().stream().map(SlingshotWorkflowDto::getId).toList());
		assertEquals("One", snapshot.workflows().get(0).getName());
		assertEquals(3, snapshot.workflows().get(0).getVersion());
		assertEquals(
				List.of("control-start", "llm", "control-end"), snapshot.workflows().get(0).getNodeTypes());
		assertEquals(
				List.of("control-start", "control-end"), snapshot.workflows().get(1).getNodeTypes());
		verify(slingshotApiClient, never()).getWorkflow(TOKEN, "workflow-9");
	}

	private static SlingshotWorkflowDto detailWithNodes(String id, String... types) {
		List<SlingshotWorkflowDto.Node> nodes =
				java.util.Arrays.stream(types)
						.map(type -> new SlingshotWorkflowDto.Node(null, type))
						.toList();
		return SlingshotWorkflowDto.builder().id(id).nodes(nodes).build();
	}

	@Test
	@DisplayName("Should not call the workflow endpoints when no task or run names a workflow")
	void fetchProjectData_NoWorkflowUsed_DoesNotFetchWorkflows() {
		givenDecryptableToken();
		givenProjectWithTasks(taskDto("task-1", "Default"));
		when(slingshotApiClient.getTaskRuns(TOKEN, "task-1")).thenReturn(List.of());

		service.fetchProjectData(toolConnection);

		verify(slingshotApiClient, never()).getWorkflows(anyString());
	}

	@Test
	@DisplayName("Should read token and cost usage for completed runs that have none stored")
	void fetchProjectData_CompletedRunWithoutStoredUsage_FetchesUsage() {
		givenDecryptableToken();
		SlingshotTaskRunDto completed =
				SlingshotTaskRunDto.builder().id("run-1").status("completed").build();
		SlingshotTaskRunDto failed = SlingshotTaskRunDto.builder().id("run-2").status("error").build();
		givenProjectWithTasks(taskDto("task-1", "Default"));
		when(slingshotApiClient.getTaskRuns(TOKEN, "task-1")).thenReturn(List.of(completed, failed));
		when(slingshotTaskRunRepository.findByBasicProjectConfigIdAndRunIdIn(
						basicProjectConfigId, Set.of("run-1")))
				.thenReturn(List.of());
		when(slingshotApiClient.getRunDetail(TOKEN, "run-1")).thenReturn(json(RUN_DETAIL));

		service.fetchProjectData(toolConnection);

		SlingshotRunUsage usage = completed.getUsage();
		assertEquals(914L, usage.totalTokens());
		assertEquals("gpt-5-2025-08-07", usage.model());
		assertNull(failed.getUsage());
		verify(slingshotApiClient, never()).getRunDetail(TOKEN, "run-2");
	}

	@Test
	@DisplayName("Should not fetch usage again for a run that already has it stored")
	void fetchProjectData_RunWithStoredUsage_SkipsRunDetail() {
		givenDecryptableToken();
		SlingshotTaskRunDto completed =
				SlingshotTaskRunDto.builder().id("run-1").status("completed").build();
		givenProjectWithTasks(taskDto("task-1", "Default"));
		when(slingshotApiClient.getTaskRuns(TOKEN, "task-1")).thenReturn(List.of(completed));
		SlingshotTaskRun stored = new SlingshotTaskRun();
		stored.setRunId("run-1");
		stored.setTotalTokens(914L);
		when(slingshotTaskRunRepository.findByBasicProjectConfigIdAndRunIdIn(
						basicProjectConfigId, Set.of("run-1")))
				.thenReturn(List.of(stored));

		service.fetchProjectData(toolConnection);

		verify(slingshotApiClient, never()).getRunDetail(anyString(), anyString());
		assertNull(completed.getUsage());
	}

	@Test
	@DisplayName("Should keep the run, without usage, when the private run detail call fails")
	void fetchProjectData_RunDetailFails_KeepsRunWithoutUsage() {
		givenDecryptableToken();
		SlingshotTaskRunDto completed =
				SlingshotTaskRunDto.builder().id("run-1").status("completed").build();
		givenProjectWithTasks(taskDto("task-1", "Default"));
		when(slingshotApiClient.getTaskRuns(TOKEN, "task-1")).thenReturn(List.of(completed));
		when(slingshotTaskRunRepository.findByBasicProjectConfigIdAndRunIdIn(
						basicProjectConfigId, Set.of("run-1")))
				.thenReturn(List.of());
		when(slingshotApiClient.getRunDetail(TOKEN, "run-1"))
				.thenThrow(new SlingshotException("GET /runs/run-1 failed: HTTP 404"));

		SlingshotProjectSnapshot snapshot = service.fetchProjectData(toolConnection);

		assertNull(completed.getUsage());
		assertEquals(1, snapshot.tasks().get(0).runs().size());
	}

	@Test
	@DisplayName("Should not touch the run detail endpoint or stored runs when it is switched off")
	void fetchProjectData_RunDetailDisabled_SkipsUsage() {
		service = serviceWithRunDetail(false);
		givenDecryptableToken();
		givenProjectWithTasks(taskDto("task-1", "Default"));
		when(slingshotApiClient.getTaskRuns(TOKEN, "task-1"))
				.thenReturn(List.of(SlingshotTaskRunDto.builder().id("run-1").status("completed").build()));

		service.fetchProjectData(toolConnection);

		verify(slingshotApiClient, never()).getRunDetail(anyString(), anyString());
		verifyNoInteractions(slingshotTaskRunRepository);
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = " ")
	@DisplayName("Should fail when the connection has no stored token")
	void fetchProjectData_NoStoredToken_ThrowsSlingshotException(String storedToken) {
		toolConnection.setPassword(storedToken);

		assertThrows(SlingshotException.class, () -> service.fetchProjectData(toolConnection));
		verifyNoInteractions(aesEncryptionService, slingshotApiClient);
	}

	@Test
	@DisplayName("Should fail when the stored token cannot be decrypted")
	void fetchProjectData_TokenNotDecryptable_ThrowsSlingshotException() {
		toolConnection.setPassword(ENCRYPTED_TOKEN);
		when(aesEncryptionService.decrypt(ENCRYPTED_TOKEN, AES_KEY)).thenReturn(null);

		SlingshotException ex =
				assertThrows(SlingshotException.class, () -> service.fetchProjectData(toolConnection));

		assertEquals(
				"No usable slingshot token for connection "
						+ toolConnection.getConnectionId()
						+ "; edit the connection and save its token again",
				ex.getMessage());
		verifyNoInteractions(slingshotApiClient);
	}

	@Test
	@DisplayName("Should fail clearly when the stored token is plain text, not encrypted")
	void fetchProjectData_PlainTextToken_ThrowsSlingshotException() {
		toolConnection.setPassword("plain_token");
		when(aesEncryptionService.decrypt("plain_token", AES_KEY))
				.thenThrow(new IllegalArgumentException("Illegal base64 character 5f"));

		SlingshotException ex =
				assertThrows(SlingshotException.class, () -> service.fetchProjectData(toolConnection));

		assertEquals(
				"No usable slingshot token for connection "
						+ toolConnection.getConnectionId()
						+ "; edit the connection and save its token again",
				ex.getMessage());
		verifyNoInteractions(slingshotApiClient);
	}

	@Test
	@DisplayName("Should propagate API failures so the step can skip the project")
	void fetchProjectData_ApiFailure_Propagates() {
		givenDecryptableToken();
		SlingshotException failure = new SlingshotException("GET /projects/project-1 failed: HTTP 500");
		when(slingshotApiClient.getProject(TOKEN, "project-1")).thenThrow(failure);

		SlingshotException thrown =
				assertThrows(SlingshotException.class, () -> service.fetchProjectData(toolConnection));

		assertSame(failure, thrown);
		verify(slingshotApiClient, never()).getProjectTasks(anyString(), anyString());
	}
}
