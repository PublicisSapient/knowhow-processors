package com.publicissapient.kpidashboard.slingshot.listener;

import org.springframework.batch.core.SkipListener;
import org.springframework.stereotype.Component;

import com.publicissapient.kpidashboard.common.model.processortool.ProcessorToolConnection;
import com.publicissapient.kpidashboard.slingshot.model.SlingshotProjectSnapshot;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
public class SlingshotSkipListener
		implements SkipListener<ProcessorToolConnection, SlingshotProjectSnapshot> {

	@Override
	public void onSkipInProcess(ProcessorToolConnection toolConnection, Throwable throwable) {
		log.error(
				"Skipped slingshot project {} (tool config {}): {}",
				toolConnection.getProjectId(),
				toolConnection.getId(),
				throwable.getMessage(),
				throwable);
	}
}
