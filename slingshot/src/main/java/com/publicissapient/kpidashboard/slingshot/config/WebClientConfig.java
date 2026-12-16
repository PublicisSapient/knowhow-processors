package com.publicissapient.kpidashboard.slingshot.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.unit.DataSize;
import org.springframework.web.reactive.function.client.WebClient;

@Configuration
public class WebClientConfig {

    @Bean
    public WebClient slingshotWebClient(WebClient.Builder webClientBuilder,
                                        @Value("${slingshot.baseUrl}") String baseUrl,
                                        @Value("${slingshot.maxResponseSize:16MB}") DataSize maxResponseSize) {
        return webClientBuilder
                .baseUrl(baseUrl)
                // task run responses embed full workflow definitions and can exceed the 256KB default
                .codecs(configurer -> configurer.defaultCodecs().maxInMemorySize((int) maxResponseSize.toBytes()))
                .build();
    }
}
