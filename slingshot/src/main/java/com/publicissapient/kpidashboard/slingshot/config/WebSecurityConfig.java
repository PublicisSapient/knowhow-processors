package com.publicissapient.kpidashboard.slingshot.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.configuration.WebSecurityCustomizer;

/** Security configuration; the Togglz console stays protected by togglz.console.secured. */
@Configuration
public class WebSecurityConfig {

	@Bean
	public WebSecurityCustomizer webSecurityCustomizer() {
		return web ->
				web.ignoring().requestMatchers("/processor/run", "/togglz-console/*", "/actuator/health");
	}
}
