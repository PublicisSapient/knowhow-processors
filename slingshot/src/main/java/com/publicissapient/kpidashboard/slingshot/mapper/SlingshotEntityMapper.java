package com.publicissapient.kpidashboard.slingshot.mapper;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Objects;

import org.springframework.stereotype.Component;

import com.publicissapient.kpidashboard.common.model.slingshot.SlingshotProject;
import com.publicissapient.kpidashboard.common.model.slingshot.SlingshotTask;
import com.publicissapient.kpidashboard.common.model.slingshot.SlingshotTaskSyncSchedule;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotProjectDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskDto;

/**
 * Copies Slingshot API data onto persisted entities. Targets are passed in so existing documents
 * (and their ids) are updated in place. Timestamps are stored in UTC.
 */
@Component
public class SlingshotEntityMapper {

	public SlingshotProject toProjectEntity(SlingshotProjectDto source, SlingshotProject target) {
		target.setProjectId(source.getId());
		target.setName(source.getName());
		target.setDescription(source.getDescription());
		target.setGitUrl(source.getGitUrl());
		target.setCreatedBy(source.getCreatedBy());
		target.setCreatedAt(toUtc(source.getCreatedAt()));
		target.setUpdatedAt(toUtc(source.getUpdatedAt()));
		return target;
	}

	public SlingshotTask toTaskEntity(SlingshotTaskDto source, SlingshotTask target) {
		target.setTaskId(source.getId());
		target.setTaskName(source.getName());
		target.setDescription(source.getDescription());
		target.setPriority(Objects.toString(source.getPriority(), null));
		target.setDueDate(source.getDueDate());
		target.setIssueId(source.getIssueId());
		target.setSchedule(toSchedule(source.getSchedule()));
		target.setCreatedBy(source.getCreatedBy());
		target.setCreatedAt(toUtc(source.getCreatedAt()));
		target.setUpdatedAt(toUtc(source.getUpdatedAt()));
		return target;
	}

	private static SlingshotTaskSyncSchedule toSchedule(SlingshotTaskDto.Schedule source) {
		if (source == null) {
			return null;
		}
		SlingshotTaskSyncSchedule schedule = new SlingshotTaskSyncSchedule();
		schedule.setCron(source.getCron());
		schedule.setEnabled(source.getEnabled());
		schedule.setTimezone(source.getTimezone());
		return schedule;
	}

	private static LocalDateTime toUtc(Instant instant) {
		return instant == null ? null : LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
	}
}
