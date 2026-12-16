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
import com.publicissapient.kpidashboard.common.model.application.ProjectToolConfig;
import com.publicissapient.kpidashboard.common.repository.application.ProjectToolConfigRepository;

import lombok.extern.slf4j.Slf4j;

/** Reads the Slingshot tool configurations of the KnowHOW project the job was launched for. */
@Slf4j
@Component
@StepScope
public class SlingshotToolConfigReader implements ItemReader<ProjectToolConfig> {

	private final ProjectToolConfigRepository projectToolConfigRepository;
	private final String basicProjectConfigId;
	private Iterator<ProjectToolConfig> iterator;

	public SlingshotToolConfigReader(ProjectToolConfigRepository projectToolConfigRepository,
			@Value("#{jobParameters['projectId']}") String basicProjectConfigId) {
		this.projectToolConfigRepository = projectToolConfigRepository;
		this.basicProjectConfigId = basicProjectConfigId;
	}

	@Override
	public ProjectToolConfig read() {
		if (iterator == null) {
			iterator = loadToolConfigs().iterator();
		}
		// returning null signals end of data to Spring Batch
		return iterator.hasNext() ? iterator.next() : null;
	}

	private List<ProjectToolConfig> loadToolConfigs() {
		List<ProjectToolConfig> toolConfigs = projectToolConfigRepository
				.findByToolNameAndBasicProjectConfigId(ProcessorConstants.SLINGSHOT, new ObjectId(basicProjectConfigId))
				.stream().filter(Objects::nonNull).filter(SlingshotToolConfigReader::isValid).toList();
		log.info("Found {} slingshot tool config(s) for project {}", toolConfigs.size(), basicProjectConfigId);
		return toolConfigs;
	}

	private static boolean isValid(ProjectToolConfig toolConfig) {
		if (toolConfig.getConnectionId() == null || StringUtils.isBlank(toolConfig.getProjectId())) {
			log.warn("Skipping slingshot tool config {}: connection or slingshot project id missing",
					toolConfig.getId());
			return false;
		}
		return true;
	}
}
