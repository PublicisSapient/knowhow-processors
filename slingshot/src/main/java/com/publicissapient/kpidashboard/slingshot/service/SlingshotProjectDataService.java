package com.publicissapient.kpidashboard.slingshot.service;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.publicissapient.kpidashboard.common.model.processortool.ProcessorToolConnection;
import com.publicissapient.kpidashboard.common.model.slingshot.SlingshotTaskRun;
import com.publicissapient.kpidashboard.common.repository.slingshot.SlingshotTaskRunRepository;
import com.publicissapient.kpidashboard.common.service.AesEncryptionService;
import com.publicissapient.kpidashboard.slingshot.client.SlingshotApiClient;
import com.publicissapient.kpidashboard.slingshot.exception.SlingshotException;
import com.publicissapient.kpidashboard.slingshot.model.SlingshotProjectSnapshot;
import com.publicissapient.kpidashboard.slingshot.model.SlingshotTaskSnapshot;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotProjectDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskRunDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotWorkflowDto;

import lombok.extern.slf4j.Slf4j;

/**
 * Fetches a Slingshot project together with its tasks, the runs of each task, the workflows they
 * use, and the token and cost usage of completed runs.
 */
@Slf4j
@Service
public class SlingshotProjectDataService {

	private static final String STATUS_COMPLETED = "completed";

	private final SlingshotApiClient slingshotApiClient;
	private final SlingshotTaskRunRepository slingshotTaskRunRepository;
	private final AesEncryptionService aesEncryptionService;
	private final String aesEncryptionKey;
	private final boolean runDetailEnabled;

	public SlingshotProjectDataService(
			SlingshotApiClient slingshotApiClient,
			SlingshotTaskRunRepository slingshotTaskRunRepository,
			AesEncryptionService aesEncryptionService,
			@Value("${aesEncryptionKey}") String aesEncryptionKey,
			@Value("${slingshot.runDetail.enabled:true}") boolean runDetailEnabled) {
		this.slingshotApiClient = slingshotApiClient;
		this.slingshotTaskRunRepository = slingshotTaskRunRepository;
		this.aesEncryptionService = aesEncryptionService;
		this.aesEncryptionKey = aesEncryptionKey;
		this.runDetailEnabled = runDetailEnabled;
	}

	public SlingshotProjectSnapshot fetchProjectData(ProcessorToolConnection toolConnection) {
		String pat = getSlingshotToken(toolConnection);
		String slingshotProjectId = toolConnection.getProjectId();

		SlingshotProjectDto project = slingshotApiClient.getProject(pat, slingshotProjectId);
		List<SlingshotTaskSnapshot> tasks =
				slingshotApiClient.getProjectTasks(pat, slingshotProjectId).stream()
						.filter(task -> StringUtils.isNotBlank(task.getId()))
						.map(
								task ->
										new SlingshotTaskSnapshot(
												withProjectId(task, project.getId()),
												fetchRuns(pat, task.getId(), project.getId())))
						.toList();
		if (runDetailEnabled) {
			addRunUsage(pat, toolConnection, tasks);
		}
		List<SlingshotWorkflowDto> workflows = fetchWorkflows(pat, tasks);
		log.info(
				"Fetched slingshot project {} with {} task(s), {} run(s) and {} workflow(s)",
				slingshotProjectId,
				tasks.size(),
				tasks.stream().mapToInt(task -> task.runs().size()).sum(),
				workflows.size());

		return new SlingshotProjectSnapshot(
				toolConnection.getBasicProjectConfigId(),
				toolConnection.getId(),
				project,
				tasks,
				workflows);
	}

	private static SlingshotTaskDto withProjectId(SlingshotTaskDto task, String projectId) {
		if (StringUtils.isBlank(task.getProjectId())) {
			task.setProjectId(projectId);
		}
		return task;
	}

	/** Runs without an id cannot be matched to a stored run, so they are left out. */
	private List<SlingshotTaskRunDto> fetchRuns(String pat, String taskId, String projectId) {
		return slingshotApiClient.getTaskRuns(pat, taskId).stream()
				.filter(run -> StringUtils.isNotBlank(run.getId()))
				.map(
						run -> {
							if (StringUtils.isBlank(run.getTaskId())) {
								run.setTaskId(taskId);
							}
							if (StringUtils.isBlank(run.getProjectId())) {
								run.setProjectId(projectId);
							}
							return run;
						})
				.toList();
	}

	/**
	 * Reads token and cost usage for completed runs that have none stored yet. The run detail call is
	 * private and may change, so a failure is logged and the run is kept without usage.
	 */
	private void addRunUsage(
			String pat, ProcessorToolConnection toolConnection, List<SlingshotTaskSnapshot> tasks) {
		List<SlingshotTaskRunDto> completedRuns =
				tasks.stream()
						.flatMap(task -> task.runs().stream())
						.filter(run -> STATUS_COMPLETED.equalsIgnoreCase(run.getStatus()))
						.toList();
		if (completedRuns.isEmpty()) {
			return;
		}
		Set<String> runIds =
				completedRuns.stream()
						.map(SlingshotTaskRunDto::getId)
						.collect(Collectors.toCollection(LinkedHashSet::new));
		Map<String, SlingshotTaskRun> storedRuns =
				slingshotTaskRunRepository
						.findByBasicProjectConfigIdAndRunIdIn(toolConnection.getBasicProjectConfigId(), runIds)
						.stream()
						.collect(
								Collectors.toMap(
										SlingshotTaskRun::getRunId, Function.identity(), (first, second) -> first));

		for (SlingshotTaskRunDto run : completedRuns) {
			SlingshotTaskRun stored = storedRuns.get(run.getId());
			if (stored != null && stored.getTotalTokens() != null) {
				continue;
			}
			try {
				SlingshotRunUsageParser.parse(slingshotApiClient.getRunDetail(pat, run.getId()))
						.ifPresent(run::setUsage);
			} catch (SlingshotException ex) {
				log.warn("Run usage not available for slingshot run {}: {}", run.getId(), ex.getMessage());
			}
		}
	}

	/**
	 * Workflows used by the project's tasks and runs. Name, version and dates come from the workflow
	 * list, the node types from the workflow itself.
	 */
	private List<SlingshotWorkflowDto> fetchWorkflows(String pat, List<SlingshotTaskSnapshot> tasks) {
		Set<String> workflowIds = new LinkedHashSet<>();
		for (SlingshotTaskSnapshot snapshot : tasks) {
			addIfPresent(workflowIds, snapshot.task().defaultWorkflowId());
			snapshot.runs().forEach(run -> addIfPresent(workflowIds, run.workflowId()));
		}
		if (workflowIds.isEmpty()) {
			return List.of();
		}
		Map<String, SlingshotWorkflowDto> listed =
				slingshotApiClient.getWorkflows(pat).stream()
						.filter(workflow -> StringUtils.isNotBlank(workflow.getId()))
						.collect(
								Collectors.toMap(
										SlingshotWorkflowDto::getId, Function.identity(), (first, second) -> first));

		return workflowIds.stream()
				.map(
						workflowId -> {
							SlingshotWorkflowDto detail = slingshotApiClient.getWorkflow(pat, workflowId);
							SlingshotWorkflowDto workflow = listed.getOrDefault(workflowId, detail);
							workflow.setNodeTypes(detail.nodeTypesFromNodes());
							return workflow;
						})
				.toList();
	}

	private static void addIfPresent(Set<String> ids, String id) {
		if (StringUtils.isNotBlank(id)) {
			ids.add(id);
		}
	}

	/** The Slingshot token is stored AES-encrypted in the connection's password field. */
	private String getSlingshotToken(ProcessorToolConnection toolConnection) {
		String encrypted = toolConnection.getPassword();
		String token = StringUtils.isBlank(encrypted) ? null : decrypt(encrypted);
		if (StringUtils.isBlank(token)) {
			throw new SlingshotException(
					"No usable slingshot token for connection "
							+ toolConnection.getConnectionId()
							+ "; edit the connection and save its token again");
		}
		return token;
	}

	/** A token saved before it was encrypted is plain text, not base64, and cannot be decrypted. */
	private String decrypt(String encrypted) {
		try {
			return aesEncryptionService.decrypt(encrypted, aesEncryptionKey);
		} catch (IllegalArgumentException ex) {
			return null;
		}
	}
}
