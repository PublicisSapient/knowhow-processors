package com.publicissapient.kpidashboard.slingshot.processor;

import org.springframework.batch.item.ItemProcessor;
import org.springframework.stereotype.Component;

import com.publicissapient.kpidashboard.common.model.application.ProjectToolConfig;
import com.publicissapient.kpidashboard.slingshot.model.SlingshotProjectSnapshot;
import com.publicissapient.kpidashboard.slingshot.service.SlingshotProjectDataService;

import lombok.RequiredArgsConstructor;

/**
 * Fetches the Slingshot data for a tool config. Failures are thrown as SlingshotException and
 * handled by the step's skip policy, so they are counted instead of silently swallowed.
 */
@Component
@RequiredArgsConstructor
public class SlingshotProjectProcessor implements ItemProcessor<ProjectToolConfig, SlingshotProjectSnapshot> {

	private final SlingshotProjectDataService slingshotProjectDataService;

	@Override
	public SlingshotProjectSnapshot process(ProjectToolConfig toolConfig) {
		return slingshotProjectDataService.fetchProjectData(toolConfig);
	}
}
