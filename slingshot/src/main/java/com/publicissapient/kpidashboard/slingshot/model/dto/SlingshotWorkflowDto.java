package com.publicissapient.kpidashboard.slingshot.model.dto;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response of {@code GET /workflows} (list element) and {@code GET /workflows/{workflowId}}. Layout
 * data, variables and other heavy fields are not mapped.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class SlingshotWorkflowDto {

	private String id;
	private String name;
	private String description;
	private Integer version;

	@JsonProperty("created_by")
	private String createdBy;

	@JsonProperty("created_at")
	private Instant createdAt;

	@JsonProperty("updated_at")
	private Instant updatedAt;

	/** Only returned by the detail call. */
	private List<Node> nodes;

	/** Distinct node types, filled in by the service from the detail call. */
	@JsonIgnore private List<String> nodeTypes;

	/** Distinct node types of the workflow, in order of appearance. */
	public List<String> nodeTypesFromNodes() {
		if (nodes == null) {
			return List.of();
		}
		return nodes.stream().map(Node::getType).filter(Objects::nonNull).distinct().toList();
	}

	@Data
	@Builder
	@NoArgsConstructor
	@AllArgsConstructor
	@JsonIgnoreProperties(ignoreUnknown = true)
	public static class Node {
		private String id;
		private String type;
	}
}
