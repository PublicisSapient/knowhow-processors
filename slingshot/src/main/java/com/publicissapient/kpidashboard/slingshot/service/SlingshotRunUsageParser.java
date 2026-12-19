package com.publicissapient.kpidashboard.slingshot.service;

import java.util.Optional;

import org.apache.commons.lang3.StringUtils;

import com.fasterxml.jackson.databind.JsonNode;
import com.publicissapient.kpidashboard.slingshot.model.SlingshotRunUsage;

/**
 * Reads token and cost usage from a run detail document. Usage sits at {@code
 * exec_metadata.allOutputs.<workflow run>.<node>.data.fullResponse.usage} and is summed over every
 * node that has it. Nothing else of the document is read, since it also holds an access token.
 */
public final class SlingshotRunUsageParser {

	private SlingshotRunUsageParser() {}

	/**
	 * @return the summed usage, or empty if no node of the run reports usage (for example a failed
	 *     run)
	 */
	public static Optional<SlingshotRunUsage> parse(JsonNode run) {
		JsonNode allOutputs = run.path("exec_metadata").path("allOutputs");
		long prompt = 0;
		long completion = 0;
		long reasoning = 0;
		long total = 0;
		double cost = 0;
		String model = null;
		boolean found = false;

		for (JsonNode workflowRun : allOutputs) {
			for (JsonNode node : workflowRun) {
				JsonNode fullResponse = node.path("data").path("fullResponse");
				JsonNode usage = fullResponse.path("usage");
				if (usage.isMissingNode() || usage.isNull()) {
					continue;
				}
				found = true;
				prompt += usage.path("prompt_tokens").asLong(0);
				completion += usage.path("completion_tokens").asLong(0);
				reasoning += usage.path("completion_tokens_details").path("reasoning_tokens").asLong(0);
				total += usage.path("total_tokens").asLong(0);
				cost += usage.path("cost").path("totalCost").asDouble(0);
				if (model == null) {
					model = StringUtils.trimToNull(fullResponse.path("model").asText(null));
				}
			}
		}
		if (!found) {
			return Optional.empty();
		}
		return Optional.of(new SlingshotRunUsage(prompt, completion, reasoning, total, cost, model));
	}
}
