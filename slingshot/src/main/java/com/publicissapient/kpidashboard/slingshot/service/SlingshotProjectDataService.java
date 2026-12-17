package com.publicissapient.kpidashboard.slingshot.service;

import java.util.List;

import org.apache.commons.lang3.StringUtils;
import org.bson.types.ObjectId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.publicissapient.kpidashboard.common.model.application.ProjectToolConfig;
import com.publicissapient.kpidashboard.common.model.connection.Connection;
import com.publicissapient.kpidashboard.common.repository.connection.ConnectionRepository;
import com.publicissapient.kpidashboard.common.service.AesEncryptionService;
import com.publicissapient.kpidashboard.slingshot.client.SlingshotApiClient;
import com.publicissapient.kpidashboard.slingshot.exception.SlingshotException;
import com.publicissapient.kpidashboard.slingshot.model.SlingshotProjectSnapshot;
import com.publicissapient.kpidashboard.slingshot.model.SlingshotTaskSnapshot;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotProjectDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskRunDto;

import lombok.extern.slf4j.Slf4j;

/** Fetches a Slingshot project together with its tasks and the runs of each task. */
@Slf4j
@Service
public class SlingshotProjectDataService {

	private final SlingshotApiClient slingshotApiClient;
	private final ConnectionRepository connectionRepository;
	private final AesEncryptionService aesEncryptionService;
	private final String aesEncryptionKey;

	public SlingshotProjectDataService(SlingshotApiClient slingshotApiClient,
			ConnectionRepository connectionRepository, AesEncryptionService aesEncryptionService,
			@Value("${aesEncryptionKey}") String aesEncryptionKey) {
		this.slingshotApiClient = slingshotApiClient;
		this.connectionRepository = connectionRepository;
		this.aesEncryptionService = aesEncryptionService;
		this.aesEncryptionKey = aesEncryptionKey;
	}

	public SlingshotProjectSnapshot fetchProjectData(ProjectToolConfig toolConfig) {
		String pat = getSlingshotToken(toolConfig.getConnectionId());
		String slingshotProjectId = toolConfig.getProjectId();

		SlingshotProjectDto project = slingshotApiClient.getProject(pat, slingshotProjectId);
		List<SlingshotTaskSnapshot> tasks = slingshotApiClient.getProjectTasks(pat, slingshotProjectId).stream()
				.filter(task -> StringUtils.isNotBlank(task.getId()))
				.map(task -> new SlingshotTaskSnapshot(task, fetchRuns(pat, task.getId())))
				.toList();
		log.info("Fetched slingshot project {} with {} task(s) and {} run(s)", slingshotProjectId, tasks.size(),
				tasks.stream().mapToInt(task -> task.runs().size()).sum());

		return new SlingshotProjectSnapshot(toolConfig.getBasicProjectConfigId(), project, tasks);
	}

	/** Runs without an id cannot be matched to a stored run, so they are left out. */
	private List<SlingshotTaskRunDto> fetchRuns(String pat, String taskId) {
		return slingshotApiClient.getTaskRuns(pat, taskId).stream()
				.filter(run -> StringUtils.isNotBlank(run.getId()))
				.toList();
	}

	/** The Slingshot token is stored AES-encrypted in the connection's password field. */
	private String getSlingshotToken(ObjectId connectionId) {
		return connectionRepository.findById(connectionId).map(Connection::getPassword)
				.filter(StringUtils::isNotBlank)
				.map(encrypted -> aesEncryptionService.decrypt(encrypted, aesEncryptionKey))
				.filter(StringUtils::isNotBlank)
				.orElseThrow(() -> new SlingshotException("No usable slingshot token for connection " + connectionId));
	}
}
