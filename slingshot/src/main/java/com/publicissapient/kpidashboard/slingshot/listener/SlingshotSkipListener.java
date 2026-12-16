package com.publicissapient.kpidashboard.slingshot.listener;

import org.springframework.batch.core.SkipListener;
import org.springframework.stereotype.Component;

import com.publicissapient.kpidashboard.common.model.application.ProjectToolConfig;
import com.publicissapient.kpidashboard.slingshot.model.SlingshotProjectSnapshot;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
public class SlingshotSkipListener implements SkipListener<ProjectToolConfig, SlingshotProjectSnapshot> {

	@Override
	public void onSkipInProcess(ProjectToolConfig toolConfig, Throwable throwable) {
		log.error("Skipped slingshot project {} (tool config {}): {}", toolConfig.getProjectId(), toolConfig.getId(),
				throwable.getMessage(), throwable);
	}
}
