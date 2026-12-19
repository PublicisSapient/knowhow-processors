package com.publicissapient.kpidashboard.slingshot.model.dto;

import java.time.Instant;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Element of {@code GET /projects/{projectId}/tasks}. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class SlingshotTaskDto {

	private String id;

	@JsonProperty("client_id")
	private String clientId;

	private String parentId;
	private String name;
	private String description;
	private Boolean interactive;
	private Object priority;
	private String dueDate;
	private Instant createdAt;
	private Instant updatedAt;
	private String createdBy;
	private String projectId;
	private String sourceBranch;
	private String issueId;
	private Map<String, Object> additionalData;
	private Schedule schedule;

	/** Workflow the task runs by default (task {@code additionalData.defaultWorkflow}), or null. */
	public String defaultWorkflowId() {
		Object workflow = additionalData == null ? null : additionalData.get("defaultWorkflow");
		return workflow == null ? null : workflow.toString();
	}

	@Data
	@Builder
	@NoArgsConstructor
	@AllArgsConstructor
	@JsonIgnoreProperties(ignoreUnknown = true)
	public static class Schedule {
		private String cron;
		private Boolean enabled;
		private String timezone;
		private String clientProjectId;
	}
}
