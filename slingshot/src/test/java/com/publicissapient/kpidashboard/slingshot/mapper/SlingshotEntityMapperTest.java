package com.publicissapient.kpidashboard.slingshot.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.time.Instant;
import java.time.LocalDateTime;

import org.bson.types.ObjectId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.publicissapient.kpidashboard.common.model.slingshot.SlingshotProject;
import com.publicissapient.kpidashboard.common.model.slingshot.SlingshotTask;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotProjectDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskDto;

@DisplayName("SlingshotEntityMapper Tests")
class SlingshotEntityMapperTest {

	private static final Instant CREATED_AT = Instant.parse("2026-12-08T07:02:09.633Z");
	private static final Instant UPDATED_AT = Instant.parse("2026-12-08T07:08:30.611Z");

	private final SlingshotEntityMapper mapper = new SlingshotEntityMapper();

	@Test
	@DisplayName("Should copy project fields onto the target, keep its id and store timestamps in UTC")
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
		assertEquals(LocalDateTime.of(2026, 12, 8, 7, 2, 9, 633_000_000), result.getCreatedAt());
		assertEquals(LocalDateTime.of(2026, 12, 8, 7, 8, 30, 611_000_000), result.getUpdatedAt());
	}

	@Test
	@DisplayName("Should leave project timestamps empty when Slingshot sends none")
	void toProjectEntity_NoTimestamps_LeavesTimestampsNull() {
		SlingshotProject result =
				mapper.toProjectEntity(
						SlingshotProjectDto.builder().id("project-1").build(), new SlingshotProject());

		assertNull(result.getCreatedAt());
		assertNull(result.getUpdatedAt());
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
		assertEquals(LocalDateTime.of(2026, 12, 8, 7, 2, 9, 633_000_000), result.getCreatedAt());
		assertEquals(LocalDateTime.of(2026, 12, 8, 7, 8, 30, 611_000_000), result.getUpdatedAt());
		assertEquals("00 09 1 * *", result.getSchedule().getCron());
		assertEquals(Boolean.TRUE, result.getSchedule().getEnabled());
		assertEquals("UTC", result.getSchedule().getTimezone());
	}

	@Test
	@DisplayName("Should leave schedule, priority and timestamps empty for an unscheduled task")
	void toTaskEntity_UnscheduledTask_LeavesOptionalFieldsNull() {
		SlingshotTask result =
				mapper.toTaskEntity(
						SlingshotTaskDto.builder().id("task-1").name("Default").build(), new SlingshotTask());

		assertEquals("task-1", result.getTaskId());
		assertNull(result.getSchedule());
		assertNull(result.getPriority());
		assertNull(result.getCreatedAt());
		assertNull(result.getUpdatedAt());
	}
}
