package com.publicissapient.kpidashboard.slingshot.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.net.URI;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.core.io.buffer.DataBufferLimitException;
import org.springframework.http.HttpStatus;
import org.springframework.util.unit.DataSize;
import org.springframework.web.reactive.function.client.WebClient;

import com.publicissapient.kpidashboard.slingshot.client.SlingshotApiClient;
import com.publicissapient.kpidashboard.slingshot.exception.SlingshotException;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskRunDto;
import com.publicissapient.kpidashboard.slingshot.support.StubClientHttpConnector;

@DisplayName("WebClientConfig Tests")
class WebClientConfigTest {

	private static final String BASE_URL = "https://slingshot.test/api/v1";

	private final StubClientHttpConnector connector = new StubClientHttpConnector();

	private SlingshotApiClient client(DataSize maxResponseSize) {
		WebClient webClient =
				new WebClientConfig()
						.slingshotWebClient(
								WebClient.builder().clientConnector(connector), BASE_URL, maxResponseSize);
		return new SlingshotApiClient(webClient, Duration.ofSeconds(5), 3, 100);
	}

	/** A task-run list whose execution metadata alone has the given size, like real workflow runs. */
	private static String runsPayload(int metadataBytes) {
		return "[{\"id\":\"run-1\",\"status\":\"completed\",\"exec_metadata\":{\"workflow\":\""
				+ "x".repeat(metadataBytes)
				+ "\"}}]";
	}

	@Test
	@DisplayName("Should resolve request paths against the configured base url")
	void slingshotWebClient_RelativePath_UsesBaseUrl() {
		connector.respond(HttpStatus.OK, "[]");

		client(DataSize.ofMegabytes(16)).getProjectTasks("pat", "project-1");

		assertEquals(
				URI.create(BASE_URL + "/projects/project-1/tasks"), connector.requests().get(0).getURI());
	}

	@Test
	@DisplayName("Should decode task-run payloads larger than WebClient's 256KB default")
	void slingshotWebClient_PayloadAboveDefaultLimit_IsDecoded() {
		connector.respond(HttpStatus.OK, runsPayload(300 * 1024));

		List<SlingshotTaskRunDto> runs = client(DataSize.ofMegabytes(16)).getTaskRuns("pat", "task-1");

		assertEquals(1, runs.size());
		assertEquals("run-1", runs.get(0).getId());
	}

	@Test
	@DisplayName("Should reject payloads above the configured limit without retrying")
	void slingshotWebClient_PayloadAboveConfiguredLimit_IsRejected() {
		connector.respond(HttpStatus.OK, runsPayload(4 * 1024));
		SlingshotApiClient client = client(DataSize.ofKilobytes(1));

		SlingshotException ex =
				assertThrows(SlingshotException.class, () -> client.getTaskRuns("pat", "task-1"));

		assertInstanceOf(DataBufferLimitException.class, NestedExceptionUtils.getMostSpecificCause(ex));
		assertEquals(1, connector.requests().size());
	}
}
