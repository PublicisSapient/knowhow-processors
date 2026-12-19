package com.publicissapient.kpidashboard.slingshot.model;

/**
 * Token and cost usage of one run, summed over its LLM nodes. Taken from the private run detail
 * call.
 */
public record SlingshotRunUsage(
		Long promptTokens,
		Long completionTokens,
		Long reasoningTokens,
		Long totalTokens,
		Double totalCost,
		String model) {}
