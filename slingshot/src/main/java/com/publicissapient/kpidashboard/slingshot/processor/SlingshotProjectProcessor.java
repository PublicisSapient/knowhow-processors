package com.publicissapient.kpidashboard.slingshot.processor;

import org.springframework.batch.item.ItemProcessor;
import org.springframework.stereotype.Component;

import com.publicissapient.kpidashboard.common.model.processortool.ProcessorToolConnection;
import com.publicissapient.kpidashboard.slingshot.model.SlingshotProjectSnapshot;
import com.publicissapient.kpidashboard.slingshot.service.SlingshotProjectDataService;

import lombok.RequiredArgsConstructor;

/**
 * Fetches the Slingshot data for a tool connection. Failures are thrown as SlingshotException and
 * handled by the step's skip policy, so they are counted instead of silently swallowed.
 */
@Component
@RequiredArgsConstructor
public class SlingshotProjectProcessor
		implements ItemProcessor<ProcessorToolConnection, SlingshotProjectSnapshot> {

	private final SlingshotProjectDataService slingshotProjectDataService;

	@Override
	public SlingshotProjectSnapshot process(ProcessorToolConnection toolConnection) {
		return slingshotProjectDataService.fetchProjectData(toolConnection);
	}
}
