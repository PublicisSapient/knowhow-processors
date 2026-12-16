package com.publicissapient.kpidashboard.slingshot.model.dto;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Element of {@code GET /tasks/{taskId}/runs}. Heavy/sensitive payload fields such as
 * exec_metadata (workflow definition, access_token) are intentionally not mapped.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class SlingshotTaskRunDto {

	private String id;

	@JsonProperty("client_id")
	private String clientId;

	private String taskId;
	private String runName;
	private String projectId;
	private String clientProjectId;
	private String status;
	private String startedBy;
	private Instant startedAt;
	private Instant finishedAt;
	private Instant expiry;
	private Object summary;
	private String commit;
	private String branchName;
	private Instant createdAt;
	private Instant updatedAt;
}
