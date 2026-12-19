package com.publicissapient.kpidashboard.slingshot.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.bson.types.ObjectId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.publicissapient.kpidashboard.common.model.slingshot.SlingshotProject;
import com.publicissapient.kpidashboard.common.model.slingshot.SlingshotTask;
import com.publicissapient.kpidashboard.common.model.slingshot.SlingshotTaskRun;
import com.publicissapient.kpidashboard.common.model.slingshot.SlingshotWorkflow;
import com.publicissapient.kpidashboard.slingshot.model.SlingshotRunUsage;
import com.publicissapient.kpidashboard.slingshot.model.SlingshotScope;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotProjectDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskRunDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotWorkflowDto;

@DisplayName("SlingshotEntityMapper Tests")
class SlingshotEntityMapperTest {

	private static final Instant CREATED_AT = Instant.parse("2026-12-08T07:02:09.633Z");
	private static final Instant UPDATED_AT = Instant.parse("2026-12-08T07:08:30.611Z");

	private final SlingshotScope scope =
			new SlingshotScope(new ObjectId(), new ObjectId(), new ObjectId());
	private final SlingshotEntityMapper mapper = new SlingshotEntityMapper();

	@Test
	@DisplayName("Should copy project fields and the scope onto the target and keep its id")
	void toProjectEntity_FullDto_CopiesFieldsOntoTarget() {
		SlingshotProjectDto dto =
				SlingshotProjectDto.builder()
						.id("project-1")
						.name("knowhow-test")
						.description("SOLID reviews")
						.gitUrl("https://github.com/PublicisSapient/knowhow-auth-api.git")
						.createdBy("user-1")
						.createdAt(CREATED_AT)
						.updatedAt(UPDATED_AT)
						.build();
		ObjectId existingId = new ObjectId();
		SlingshotProject target = new SlingshotProject();
		target.setId(existingId);

		SlingshotProject result = mapper.toProjectEntity(dto, target, scope);

		assertSame(target, result);
		assertEquals(existingId, result.getId());
		assertEquals(scope.processorId(), result.getProcessorId());
		assertEquals(scope.basicProjectConfigId(), result.getBasicProjectConfigId());
		assertEquals(scope.projectToolConfigId(), result.getProjectToolConfigId());
		assertEquals("project-1", result.getProjectId());
		assertEquals("knowhow-test", result.getName());
		assertEquals("SOLID reviews", result.getDescription());
		assertEquals("https://github.com/PublicisSapient/knowhow-auth-api.git", result.getGitUrl());
		assertEquals("user-1", result.getCreatedBy());
		assertEquals(CREATED_AT, result.getCreatedAt());
		assertEquals(UPDATED_AT, result.getUpdatedAt());
	}

	@Test
	@DisplayName(
			"Should copy task fields, its project, default workflow, sync schedule and the scope")
	void toTaskEntity_ScheduledTask_CopiesFieldsAndSchedule() {
		SlingshotTaskDto dto =
				SlingshotTaskDto.builder()
						.id("task-1")
						.projectId("project-1")
						.name("knowhow-auth java solid check")
						.description("monthly review")
						.priority(2)
						.dueDate("2026-12-31")
						.issueId("ISSUE-1")
						.additionalData(Map.of("defaultWorkflow", "workflow-1"))
						.createdBy("user-1")
						.createdAt(CREATED_AT)
						.updatedAt(UPDATED_AT)
						.schedule(
								SlingshotTaskDto.Schedule.builder()
										.cron("00 09 1 * *")
										.enabled(true)
										.timezone("UTC")
										.clientProjectId("client-project-1")
										.build())
						.build();
		SlingshotTask target = new SlingshotTask();

		SlingshotTask result = mapper.toTaskEntity(dto, target, scope);

		assertSame(target, result);
		assertEquals(scope.basicProjectConfigId(), result.getBasicProjectConfigId());
		assertEquals(scope.projectToolConfigId(), result.getProjectToolConfigId());
		assertEquals("task-1", result.getTaskId());
		assertEquals("project-1", result.getProjectId());
		assertEquals("workflow-1", result.getDefaultWorkflowId());
		assertEquals("knowhow-auth java solid check", result.getTaskName());
		assertEquals("monthly review", result.getDescription());
		assertEquals("2", result.getPriority());
		assertEquals("2026-12-31", result.getDueDate());
		assertEquals("ISSUE-1", result.getIssueId());
		assertEquals("user-1", result.getCreatedBy());
		assertEquals(CREATED_AT, result.getCreatedAt());
		assertEquals(UPDATED_AT, result.getUpdatedAt());
		assertEquals("00 09 1 * *", result.getSchedule().getCron());
		assertEquals(Boolean.TRUE, result.getSchedule().getEnabled());
		assertEquals("UTC", result.getSchedule().getTimezone());
	}

	@Test
	@DisplayName("Should leave schedule, priority and default workflow empty for a plain task")
	void toTaskEntity_UnscheduledTask_LeavesOptionalFieldsNull() {
		SlingshotTask result =
				mapper.toTaskEntity(
						SlingshotTaskDto.builder().id("task-1").name("Default").build(),
						new SlingshotTask(),
						scope);

		assertEquals("task-1", result.getTaskId());
		assertNull(result.getSchedule());
		assertNull(result.getPriority());
		assertNull(result.getDefaultWorkflowId());
	}

	@Test
	@DisplayName("Should copy run fields, its workflow, summary and the scope onto the target")
	void toTaskRunEntity_FinishedRun_CopiesFieldsOntoTarget() {
		SlingshotTaskRunDto dto =
				SlingshotTaskRunDto.builder()
						.id("run-1")
						.taskId("task-1")
						.projectId("project-1")
						.runName("Tuesday, December 8, 2026 at 12:39 PM")
						.status("completed")
						.startedBy("user-1")
						.startedAt(Instant.parse("2026-12-08T07:09:28.813Z"))
						.finishedAt(Instant.parse("2026-12-08T07:10:05.704Z"))
						.summary("all good")
						.commit("4f2c1a9")
						.branchName("slingshot/solid-review")
						.overrides(Map.of("workflow", "workflow-1"))
						.createdAt(Instant.parse("2026-12-08T07:09:28.812Z"))
						.updatedAt(Instant.parse("2026-12-08T07:10:05.783Z"))
						.build();
		ObjectId existingId = new ObjectId();
		SlingshotTaskRun target = new SlingshotTaskRun();
		target.setId(existingId);

		SlingshotTaskRun result = mapper.toTaskRunEntity(dto, target, scope);

		assertSame(target, result);
		assertEquals(existingId, result.getId());
		assertEquals(scope.processorId(), result.getProcessorId());
		assertEquals(scope.basicProjectConfigId(), result.getBasicProjectConfigId());
		assertEquals(scope.projectToolConfigId(), result.getProjectToolConfigId());
		assertEquals("run-1", result.getRunId());
		assertEquals("task-1", result.getTaskId());
		assertEquals("project-1", result.getProjectId());
		assertEquals("workflow-1", result.getWorkflowId());
		assertEquals("Tuesday, December 8, 2026 at 12:39 PM", result.getRunName());
		assertEquals("completed", result.getStatus());
		assertEquals("user-1", result.getStartedBy());
		assertEquals(Instant.parse("2026-12-08T07:09:28.813Z"), result.getStartedAt());
		assertEquals(Instant.parse("2026-12-08T07:10:05.704Z"), result.getFinishedAt());
		assertEquals("all good", result.getSummary());
		assertEquals("4f2c1a9", result.getCommit());
		assertEquals("slingshot/solid-review", result.getBranchName());
		assertEquals(Instant.parse("2026-12-08T07:09:28.812Z"), result.getCreatedAt());
		assertEquals(Instant.parse("2026-12-08T07:10:05.783Z"), result.getUpdatedAt());
	}

	@Test
	@DisplayName(
			"Should leave the finish time, commit, branch and workflow empty for a run in progress")
	void toTaskRunEntity_RunInProgress_LeavesMissingFieldsNull() {
		SlingshotTaskRun result =
				mapper.toTaskRunEntity(
						SlingshotTaskRunDto.builder()
								.id("run-1")
								.status("running")
								.startedAt(Instant.parse("2026-12-08T07:09:28.813Z"))
								.build(),
						new SlingshotTaskRun(),
						scope);

		assertEquals("running", result.getStatus());
		assertEquals(Instant.parse("2026-12-08T07:09:28.813Z"), result.getStartedAt());
		assertNull(result.getFinishedAt());
		assertNull(result.getCommit());
		assertNull(result.getBranchName());
		assertNull(result.getWorkflowId());
		assertNull(result.getTotalTokens());
	}

	@Test
	@DisplayName("Should copy token and cost usage onto the run when it was fetched")
	void toTaskRunEntity_RunWithUsage_CopiesUsage() {
		SlingshotTaskRunDto dto = SlingshotTaskRunDto.builder().id("run-1").status("completed").build();
		dto.setUsage(new SlingshotRunUsage(22L, 892L, 640L, 914L, 0.008589, "gpt-5-2025-08-07"));

		SlingshotTaskRun result = mapper.toTaskRunEntity(dto, new SlingshotTaskRun(), scope);

		assertEquals(22L, result.getPromptTokens());
		assertEquals(892L, result.getCompletionTokens());
		assertEquals(640L, result.getReasoningTokens());
		assertEquals(914L, result.getTotalTokens());
		assertEquals(0.008589, result.getTotalCost());
		assertEquals("gpt-5-2025-08-07", result.getModel());
	}

	@Test
	@DisplayName("Should keep the stored usage of a run when no usage was fetched this time")
	void toTaskRunEntity_NoUsageFetched_KeepsStoredUsage() {
		SlingshotTaskRun stored = new SlingshotTaskRun();
		stored.setTotalTokens(914L);
		stored.setModel("gpt-5-2025-08-07");

		SlingshotTaskRun result =
				mapper.toTaskRunEntity(
						SlingshotTaskRunDto.builder().id("run-1").status("completed").build(), stored, scope);

		assertEquals(914L, result.getTotalTokens());
		assertEquals("gpt-5-2025-08-07", result.getModel());
	}

	@Test
	@DisplayName("Should never map the run's execution metadata or access token")
	void toTaskRunEntity_Always_DoesNotExposeExecutionMetadata() {
		SlingshotTaskRun result =
				mapper.toTaskRunEntity(
						SlingshotTaskRunDto.builder().id("run-1").build(), new SlingshotTaskRun(), scope);

		boolean hasExecMetadataField =
				java.util.Arrays.stream(SlingshotTaskRun.class.getDeclaredFields())
						.anyMatch(
								field ->
										field.getName().toLowerCase().contains("execmetadata")
												|| field.getName().toLowerCase().contains("accesstoken"));
		assertEquals(false, hasExecMetadataField);
		assertEquals("run-1", result.getRunId());
	}

	@Test
	@DisplayName("Should copy workflow fields, node types and the scope")
	void toWorkflowEntity_FullDto_CopiesFields() {
		SlingshotWorkflowDto dto =
				SlingshotWorkflowDto.builder()
						.id("workflow-1")
						.name("Java SOLID Compliance Review Workflow")
						.description("reviews java code")
						.version(4)
						.createdBy("user-1")
						.createdAt(CREATED_AT)
						.updatedAt(UPDATED_AT)
						.nodeTypes(List.of("control-start", "llm", "control-end"))
						.build();

		SlingshotWorkflow result = mapper.toWorkflowEntity(dto, new SlingshotWorkflow(), scope);

		assertEquals(scope.basicProjectConfigId(), result.getBasicProjectConfigId());
		assertEquals(scope.projectToolConfigId(), result.getProjectToolConfigId());
		assertEquals("workflow-1", result.getWorkflowId());
		assertEquals("Java SOLID Compliance Review Workflow", result.getName());
		assertEquals("reviews java code", result.getDescription());
		assertEquals(4, result.getVersion());
		assertEquals(List.of("control-start", "llm", "control-end"), result.getNodeTypes());
		assertEquals("user-1", result.getCreatedBy());
		assertEquals(CREATED_AT, result.getCreatedAt());
		assertEquals(UPDATED_AT, result.getUpdatedAt());
	}
}
