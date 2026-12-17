package com.publicissapient.kpidashboard.slingshot.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.time.Instant;

import org.bson.types.ObjectId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.publicissapient.kpidashboard.common.model.slingshot.SlingshotProject;
import com.publicissapient.kpidashboard.common.model.slingshot.SlingshotTask;
import com.publicissapient.kpidashboard.common.model.slingshot.SlingshotTaskRun;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotProjectDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskRunDto;

@DisplayName("SlingshotEntityMapper Tests")
class SlingshotEntityMapperTest {

	private static final Instant CREATED_AT = Instant.parse("2026-12-08T07:02:09.633Z");
	private static final Instant UPDATED_AT = Instant.parse("2026-12-08T07:08:30.611Z");

	private final SlingshotEntityMapper mapper = new SlingshotEntityMapper();

	@Test
	@DisplayName("Should copy project fields onto the target and keep its id")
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

		SlingshotProject result = mapper.toProjectEntity(dto, target);

		assertSame(target, result);
		assertEquals(existingId, result.getId());
		assertEquals("project-1", result.getProjectId());
		assertEquals("knowhow-test", result.getName());
		assertEquals("SOLID reviews", result.getDescription());
		assertEquals("https://github.com/PublicisSapient/knowhow-auth-api.git", result.getGitUrl());
		assertEquals("user-1", result.getCreatedBy());
		assertEquals(CREATED_AT, result.getCreatedAt());
		assertEquals(UPDATED_AT, result.getUpdatedAt());
	}

	@Test
	@DisplayName("Should copy task fields and its sync schedule")
	void toTaskEntity_ScheduledTask_CopiesFieldsAndSchedule() {
		SlingshotTaskDto dto =
				SlingshotTaskDto.builder()
						.id("task-1")
						.name("knowhow-auth java solid check")
						.description("monthly review")
						.priority(2)
						.dueDate("2026-12-31")
						.issueId("ISSUE-1")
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

		SlingshotTask result = mapper.toTaskEntity(dto, target);

		assertSame(target, result);
		assertEquals("task-1", result.getTaskId());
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
	@DisplayName("Should leave schedule and priority empty for an unscheduled task")
	void toTaskEntity_UnscheduledTask_LeavesOptionalFieldsNull() {
		SlingshotTask result =
				mapper.toTaskEntity(
						SlingshotTaskDto.builder().id("task-1").name("Default").build(), new SlingshotTask());

		assertEquals("task-1", result.getTaskId());
		assertNull(result.getSchedule());
		assertNull(result.getPriority());
	}

	@Test
	@DisplayName("Should copy run fields onto the target and keep its id")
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
						.commit("4f2c1a9")
						.branchName("slingshot/solid-review")
						.createdAt(Instant.parse("2026-12-08T07:09:28.812Z"))
						.updatedAt(Instant.parse("2026-12-08T07:10:05.783Z"))
						.build();
		ObjectId existingId = new ObjectId();
		SlingshotTaskRun target = new SlingshotTaskRun();
		target.setId(existingId);

		SlingshotTaskRun result = mapper.toTaskRunEntity(dto, target);

		assertSame(target, result);
		assertEquals(existingId, result.getId());
		assertEquals("run-1", result.getRunId());
		assertEquals("task-1", result.getTaskId());
		assertEquals("project-1", result.getProjectId());
		assertEquals("Tuesday, December 8, 2026 at 12:39 PM", result.getRunName());
		assertEquals("completed", result.getStatus());
		assertEquals("user-1", result.getStartedBy());
		assertEquals(Instant.parse("2026-12-08T07:09:28.813Z"), result.getStartedAt());
		assertEquals(Instant.parse("2026-12-08T07:10:05.704Z"), result.getFinishedAt());
		assertEquals("4f2c1a9", result.getCommit());
		assertEquals("slingshot/solid-review", result.getBranchName());
		assertEquals(Instant.parse("2026-12-08T07:09:28.812Z"), result.getCreatedAt());
		assertEquals(Instant.parse("2026-12-08T07:10:05.783Z"), result.getUpdatedAt());
	}

	@Test
	@DisplayName("Should leave the finish time, commit and branch empty for a run still in progress")
	void toTaskRunEntity_RunInProgress_LeavesMissingFieldsNull() {
		SlingshotTaskRun result =
				mapper.toTaskRunEntity(
						SlingshotTaskRunDto.builder()
								.id("run-1")
								.status("running")
								.startedAt(Instant.parse("2026-12-08T07:09:28.813Z"))
								.build(),
						new SlingshotTaskRun());

		assertEquals("running", result.getStatus());
		assertEquals(Instant.parse("2026-12-08T07:09:28.813Z"), result.getStartedAt());
		assertNull(result.getFinishedAt());
		assertNull(result.getCommit());
		assertNull(result.getBranchName());
	}
}
