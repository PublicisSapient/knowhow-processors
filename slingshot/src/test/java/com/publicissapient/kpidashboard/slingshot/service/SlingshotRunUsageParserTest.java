package com.publicissapient.kpidashboard.slingshot.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.publicissapient.kpidashboard.slingshot.model.SlingshotRunUsage;

@DisplayName("SlingshotRunUsageParser Tests")
class SlingshotRunUsageParserTest {

	private static JsonNode json(String text) {
		try {
			return new ObjectMapper().readTree(text);
		} catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

	@Test
	@DisplayName("Should read tokens, cost and model of a completed run")
	void parse_CompletedRun_ReturnsUsage() {
		JsonNode run =
				json(
						"""
						{"exec_metadata": {"access_token": "dummy-access-token", "allOutputs": {"wf-run": {
						"End": {"data": {"endTime": "2026-12-02T14:49:05.377Z"}, "status": "success"},
						"LLM": {"data": {"fullResponse": {"model": "gpt-5-2025-08-07",
						"usage": {"total_tokens": 914, "prompt_tokens": 22, "completion_tokens": 892,
						"completion_tokens_details": {"reasoning_tokens": 640},
						"cost": {"totalCost": 0.008589}}}}, "status": "success"}}}}}
						""");

		Optional<SlingshotRunUsage> usage = SlingshotRunUsageParser.parse(run);

		assertTrue(usage.isPresent());
		assertEquals(22L, usage.get().promptTokens());
		assertEquals(892L, usage.get().completionTokens());
		assertEquals(640L, usage.get().reasoningTokens());
		assertEquals(914L, usage.get().totalTokens());
		assertEquals(0.008589, usage.get().totalCost());
		assertEquals("gpt-5-2025-08-07", usage.get().model());
	}

	@Test
	@DisplayName("Should sum the usage of every node that reports it and keep the first model")
	void parse_TwoLlmNodes_SumsUsage() {
		JsonNode run =
				json(
						"""
						{"exec_metadata": {"allOutputs": {"wf-run": {
						"LLM": {"data": {"fullResponse": {"model": "model-a",
						"usage": {"total_tokens": 10, "prompt_tokens": 4, "completion_tokens": 6,
						"cost": {"totalCost": 0.5}}}}},
						"LLM2": {"data": {"fullResponse": {"model": "model-b",
						"usage": {"total_tokens": 20, "prompt_tokens": 5, "completion_tokens": 15,
						"cost": {"totalCost": 0.25}}}}}}}}}
						""");

		SlingshotRunUsage usage = SlingshotRunUsageParser.parse(run).orElseThrow();

		assertEquals(30L, usage.totalTokens());
		assertEquals(9L, usage.promptTokens());
		assertEquals(21L, usage.completionTokens());
		assertEquals(0L, usage.reasoningTokens());
		assertEquals(0.75, usage.totalCost());
		assertEquals("model-a", usage.model());
	}

	@Test
	@DisplayName("Should return nothing for a failed run whose nodes report no usage")
	void parse_FailedRun_ReturnsEmpty() {
		JsonNode run =
				json(
						"""
						{"exec_metadata": {"allOutputs": {"wf-run": {
						"start": {"status": "success"}, "LLM": {"status": "error"}, "End": {"status": "skipped"}}}}}
						""");

		assertTrue(SlingshotRunUsageParser.parse(run).isEmpty());
	}

	@Test
	@DisplayName("Should return nothing when the run has no execution metadata")
	void parse_NoExecutionMetadata_ReturnsEmpty() {
		assertTrue(SlingshotRunUsageParser.parse(json("{\"id\": \"run-1\"}")).isEmpty());
	}
}
