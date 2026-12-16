package com.publicissapient.kpidashboard.slingshot.model.dto;

import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Response of {@code GET /projects/{projectId}}. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class SlingshotProjectDto {

	private String id;

	@JsonProperty("client_id")
	private String clientId;

	private String name;

	private String description;

	@JsonProperty("giturl")
	private String gitUrl;

	@JsonProperty("credential_id")
	private String credentialId;

	@JsonProperty("display_data")
	private DisplayData displayData;

	@JsonProperty("created_by")
	private String createdBy;

	@JsonProperty("tasks_synced_at")
	private Instant tasksSyncedAt;

	@JsonProperty("created_at")
	private Instant createdAt;

	@JsonProperty("updated_at")
	private Instant updatedAt;

	@JsonProperty("sync_locked")
	private Boolean syncLocked;

	@JsonProperty("issuelabels")
	private List<String> issueLabels;

	@Data
	@Builder
	@NoArgsConstructor
	@AllArgsConstructor
	@JsonIgnoreProperties(ignoreUnknown = true)
	public static class DisplayData {
		private List<String> tags;
		private String type;
		private String category;
	}
}
