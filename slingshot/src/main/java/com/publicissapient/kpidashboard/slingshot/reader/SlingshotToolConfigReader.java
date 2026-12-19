package com.publicissapient.kpidashboard.slingshot.reader;

import java.util.Iterator;
import java.util.List;
import java.util.Objects;

import org.apache.commons.lang3.StringUtils;
import org.bson.types.ObjectId;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.item.ItemReader;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.publicissapient.kpidashboard.common.constant.ProcessorConstants;
import com.publicissapient.kpidashboard.common.model.processortool.ProcessorToolConnection;
import com.publicissapient.kpidashboard.common.processortool.service.ProcessorToolConnectionService;

import lombok.extern.slf4j.Slf4j;

/** Reads the Slingshot tool connections of the KnowHOW project the job was launched for. */
@Slf4j
@Component
@StepScope
public class SlingshotToolConfigReader implements ItemReader<ProcessorToolConnection> {

	private final ProcessorToolConnectionService processorToolConnectionService;
	private final String basicProjectConfigId;
	private Iterator<ProcessorToolConnection> iterator;

	public SlingshotToolConfigReader(
			ProcessorToolConnectionService processorToolConnectionService,
			@Value("#{jobParameters['projectId']}") String basicProjectConfigId) {
		this.processorToolConnectionService = processorToolConnectionService;
		this.basicProjectConfigId = basicProjectConfigId;
	}

	@Override
	public ProcessorToolConnection read() {
		if (iterator == null) {
			iterator = loadToolConnections().iterator();
		}
		// returning null signals end of data to Spring Batch
		return iterator.hasNext() ? iterator.next() : null;
	}

	private List<ProcessorToolConnection> loadToolConnections() {
		List<ProcessorToolConnection> toolConnections =
				processorToolConnectionService
						.findByToolAndBasicProjectConfigId(
								ProcessorConstants.SLINGSHOT, new ObjectId(basicProjectConfigId))
						.stream()
						.filter(Objects::nonNull)
						.filter(SlingshotToolConfigReader::isValid)
						.toList();
		log.info(
				"Found {} slingshot tool config(s) for project {}",
				toolConnections.size(),
				basicProjectConfigId);
		return toolConnections;
	}

	private static boolean isValid(ProcessorToolConnection toolConnection) {
		if (toolConnection.getConnectionId() == null
				|| StringUtils.isBlank(toolConnection.getProjectId())) {
			log.warn(
					"Skipping slingshot tool config {}: connection or slingshot project id missing",
					toolConnection.getId());
			return false;
		}
		return true;
	}
}
