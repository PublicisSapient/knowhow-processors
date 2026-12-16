package com.publicissapient.kpidashboard.slingshot.support;

import java.net.URI;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import java.util.function.Supplier;

import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.reactive.ClientHttpConnector;
import org.springframework.http.client.reactive.ClientHttpRequest;
import org.springframework.http.client.reactive.ClientHttpResponse;
import org.springframework.mock.http.client.reactive.MockClientHttpRequest;
import org.springframework.mock.http.client.reactive.MockClientHttpResponse;

import reactor.core.publisher.Mono;

/**
 * Scripted {@link ClientHttpConnector}. Requests go through the real WebClient pipeline (codecs,
 * status handling, size limits) while responses are served in the order they were scripted. The
 * last scripted response is repeated for any further request, which keeps retry scenarios short.
 */
public class StubClientHttpConnector implements ClientHttpConnector {

	private final ConcurrentLinkedDeque<Supplier<Mono<ClientHttpResponse>>> responses =
			new ConcurrentLinkedDeque<>();
	private final List<MockClientHttpRequest> requests = new CopyOnWriteArrayList<>();

	public StubClientHttpConnector respond(HttpStatus status) {
		return respond(status, null);
	}

	public StubClientHttpConnector respond(HttpStatus status, String jsonBody) {
		responses.add(
				() -> {
					MockClientHttpResponse response = new MockClientHttpResponse(status);
					response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
					if (jsonBody != null) {
						response.setBody(jsonBody);
					}
					return Mono.just(response);
				});
		return this;
	}

	public StubClientHttpConnector fail(Throwable error) {
		responses.add(() -> Mono.error(error));
		return this;
	}

	public StubClientHttpConnector hang() {
		responses.add(Mono::never);
		return this;
	}

	public List<MockClientHttpRequest> requests() {
		return requests;
	}

	@Override
	public Mono<ClientHttpResponse> connect(
			HttpMethod method, URI uri, Function<? super ClientHttpRequest, Mono<Void>> requestCallback) {
		Supplier<Mono<ClientHttpResponse>> next =
				responses.size() > 1 ? responses.poll() : responses.peek();
		if (next == null) {
			throw new IllegalStateException("No response scripted for " + method + " " + uri);
		}
		MockClientHttpRequest request = new MockClientHttpRequest(method, uri);
		requests.add(request);
		return requestCallback.apply(request).then(Mono.defer(next));
	}
}
