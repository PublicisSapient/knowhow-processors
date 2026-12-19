package com.publicissapient.kpidashboard.slingshot.listener;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.bson.types.ObjectId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import com.publicissapient.kpidashboard.common.model.processortool.ProcessorToolConnection;
import com.publicissapient.kpidashboard.slingshot.exception.SlingshotException;
import com.publicissapient.kpidashboard.slingshot.support.SlingshotFixtures;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

@DisplayName("SlingshotSkipListener Tests")
class SlingshotSkipListenerTest {

	private final Logger logger = (Logger) LoggerFactory.getLogger(SlingshotSkipListener.class);
	private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

	@BeforeEach
	void attachAppender() {
		appender.start();
		logger.addAppender(appender);
	}

	@AfterEach
	void detachAppender() {
		logger.detachAppender(appender);
		appender.stop();
	}

	@Test
	@DisplayName(
			"Should log the skipped project, its tool config and the failure with its stack trace")
	void onSkipInProcess_FailedProject_LogsErrorWithCause() {
		ProcessorToolConnection toolConfig =
				SlingshotFixtures.toolConfig(new ObjectId(), new ObjectId(), "project-1");
		SlingshotException failure = new SlingshotException("GET /projects/project-1 failed: HTTP 500");

		new SlingshotSkipListener().onSkipInProcess(toolConfig, failure);

		assertEquals(1, appender.list.size());
		ILoggingEvent event = appender.list.get(0);
		assertEquals(Level.ERROR, event.getLevel());
		assertEquals(
				"Skipped slingshot project project-1 (tool config "
						+ toolConfig.getId()
						+ "): GET /projects/project-1 failed: HTTP 500",
				event.getFormattedMessage());
		assertEquals(SlingshotException.class.getName(), event.getThrowableProxy().getClassName());
	}
}
