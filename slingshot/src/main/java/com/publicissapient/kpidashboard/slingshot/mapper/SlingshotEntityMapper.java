package com.publicissapient.kpidashboard.slingshot.mapper;

import java.util.Objects;

import org.springframework.stereotype.Component;

import com.publicissapient.kpidashboard.common.model.slingshot.SlingshotProject;
import com.publicissapient.kpidashboard.common.model.slingshot.SlingshotTask;
import com.publicissapient.kpidashboard.common.model.slingshot.SlingshotTaskRun;
import com.publicissapient.kpidashboard.common.model.slingshot.SlingshotTaskSyncSchedule;
import com.publicissapient.kpidashboard.common.model.slingshot.SlingshotWorkflow;
import com.publicissapient.kpidashboard.slingshot.model.SlingshotRunUsage;
import com.publicissapient.kpidashboard.slingshot.model.SlingshotScope;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotProjectDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskRunDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotWorkflowDto;

/**
 * Copies Slingshot API data onto persisted entities. Targets are passed in so existing documents
 * (and their ids) are updated in place. Every entity is stamped with the KnowHOW ids of its {@link
 * SlingshotScope}.
 *
 * <p>Fields that hold secrets, such as the run's exec_metadata and access token, are never mapped.
 */
@Component
public class SlingshotEntityMapper {

	public SlingshotProject toProjectEntity(
			SlingshotProjectDto source, SlingshotProject target, SlingshotScope scope) {
		target.setProcessorId(scope.processorId());
		target.setBasicProjectConfigId(scope.basicProjectConfigId());
		target.setProjectToolConfigId(scope.projectToolConfigId());
		target.setProjectId(source.getId());
		target.setName(source.getName());
		target.setDescription(source.getDescription());
		target.setGitUrl(source.getGitUrl());
		target.setCreatedBy(source.getCreatedBy());
		target.setCreatedAt(source.getCreatedAt());
		target.setUpdatedAt(source.getUpdatedAt());
		return target;
	}

	public SlingshotTask toTaskEntity(
			SlingshotTaskDto source, SlingshotTask target, SlingshotScope scope) {
		target.setProcessorId(scope.processorId());
		target.setBasicProjectConfigId(scope.basicProjectConfigId());
		target.setProjectToolConfigId(scope.projectToolConfigId());
		target.setTaskId(source.getId());
		target.setProjectId(source.getProjectId());
		target.setDefaultWorkflowId(source.defaultWorkflowId());
		target.setTaskName(source.getName());
		target.setDescription(source.getDescription());
		target.setPriority(Objects.toString(source.getPriority(), null));
		target.setDueDate(source.getDueDate());
		target.setIssueId(source.getIssueId());
		target.setSchedule(toSchedule(source.getSchedule()));
		target.setCreatedBy(source.getCreatedBy());
		target.setCreatedAt(source.getCreatedAt());
		target.setUpdatedAt(source.getUpdatedAt());
		return target;
	}

	public SlingshotTaskRun toTaskRunEntity(
			SlingshotTaskRunDto source, SlingshotTaskRun target, SlingshotScope scope) {
		target.setProcessorId(scope.processorId());
		target.setBasicProjectConfigId(scope.basicProjectConfigId());
		target.setProjectToolConfigId(scope.projectToolConfigId());
		target.setRunId(source.getId());
		target.setTaskId(source.getTaskId());
		target.setProjectId(source.getProjectId());
		target.setWorkflowId(source.workflowId());
		target.setRunName(source.getRunName());
		target.setStatus(source.getStatus());
		target.setStartedBy(source.getStartedBy());
		target.setStartedAt(source.getStartedAt());
		target.setFinishedAt(source.getFinishedAt());
		target.setSummary(source.getSummary());
		target.setCommit(source.getCommit());
		target.setBranchName(source.getBranchName());
		target.setCreatedAt(source.getCreatedAt());
		target.setUpdatedAt(source.getUpdatedAt());
		// usage is only fetched once per completed run; a stored value is kept when none was fetched
		SlingshotRunUsage usage = source.getUsage();
		if (usage != null) {
			target.setPromptTokens(usage.promptTokens());
			target.setCompletionTokens(usage.completionTokens());
			target.setReasoningTokens(usage.reasoningTokens());
			target.setTotalTokens(usage.totalTokens());
			target.setTotalCost(usage.totalCost());
			target.setModel(usage.model());
		}
		return target;
	}

	public SlingshotWorkflow toWorkflowEntity(
			SlingshotWorkflowDto source, SlingshotWorkflow target, SlingshotScope scope) {
		target.setProcessorId(scope.processorId());
		target.setBasicProjectConfigId(scope.basicProjectConfigId());
		target.setProjectToolConfigId(scope.projectToolConfigId());
		target.setWorkflowId(source.getId());
		target.setName(source.getName());
		target.setDescription(source.getDescription());
		target.setVersion(source.getVersion());
		target.setNodeTypes(source.getNodeTypes());
		target.setCreatedBy(source.getCreatedBy());
		target.setCreatedAt(source.getCreatedAt());
		target.setUpdatedAt(source.getUpdatedAt());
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
}
