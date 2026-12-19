package com.publicissapient.kpidashboard.slingshot.service;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.apache.commons.collections4.CollectionUtils;
import org.bson.types.ObjectId;
import org.slf4j.MDC;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.StepExecution;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;

import com.publicissapient.kpidashboard.common.constant.ProcessorConstants;
import com.publicissapient.kpidashboard.common.executor.ProcessorJobExecutor;
import com.publicissapient.kpidashboard.common.model.application.ProjectBasicConfig;
import com.publicissapient.kpidashboard.common.model.application.ProjectToolConfig;
import com.publicissapient.kpidashboard.common.repository.application.ProjectBasicConfigRepository;
import com.publicissapient.kpidashboard.common.repository.application.ProjectToolConfigRepository;
import com.publicissapient.kpidashboard.common.repository.generic.ProcessorRepository;
import com.publicissapient.kpidashboard.common.service.ProcessorExecutionTraceLogService;
import com.publicissapient.kpidashboard.slingshot.constant.SlingshotConstants;
import com.publicissapient.kpidashboard.slingshot.model.SlingshotProcessor;
import com.publicissapient.kpidashboard.slingshot.repository.SlingshotProcessorRepository;

import lombok.extern.slf4j.Slf4j;

/**
 * Scheduled (and on-demand) entry point of the processor. Launches the slingshot batch job once per
 * selected project that has a slingshot tool configured, sequentially, and records the outcome per
 * project in the processor execution trace log.
 */
@Slf4j
@Component
public class SlingshotProcessorJobExecutor extends ProcessorJobExecutor<SlingshotProcessor> {

	private static final String MDC_PROJECT = "project";
	private static final String MDC_TOTAL_CONFIGURED = "TotalConfiguredProject";
	private static final String MDC_TOTAL_SELECTED = "TotalSelectedProjectsForProcessing";

	private final ProjectBasicConfigRepository projectConfigRepository;
	private final ProjectToolConfigRepository projectToolConfigRepository;
	private final SlingshotProcessorRepository slingshotProcessorRepository;
	private final ProcessorExecutionTraceLogService processorExecutionTraceLogService;
	private final JobLauncher jobLauncher;
	private final Job fetchSlingshotDataJob;
	private final String cron;

	@SuppressWarnings("java:S107")
	public SlingshotProcessorJobExecutor(
			TaskScheduler taskScheduler,
			ProjectBasicConfigRepository projectConfigRepository,
			ProjectToolConfigRepository projectToolConfigRepository,
			SlingshotProcessorRepository slingshotProcessorRepository,
			ProcessorExecutionTraceLogService processorExecutionTraceLogService,
			JobLauncher jobLauncher,
			@Qualifier(SlingshotConstants.JOB_NAME) Job fetchSlingshotDataJob,
			@Value("${slingshot.cron}") String cron) {
		super(taskScheduler, SlingshotConstants.PROCESSOR_NAME);
		this.projectConfigRepository = projectConfigRepository;
		this.projectToolConfigRepository = projectToolConfigRepository;
		this.slingshotProcessorRepository = slingshotProcessorRepository;
		this.processorExecutionTraceLogService = processorExecutionTraceLogService;
		this.jobLauncher = jobLauncher;
		this.fetchSlingshotDataJob = fetchSlingshotDataJob;
		this.cron = cron;
	}

	@Override
	public SlingshotProcessor getProcessor() {
		return SlingshotProcessor.prototype();
	}

	@Override
	public ProcessorRepository<SlingshotProcessor> getProcessorRepository() {
		return slingshotProcessorRepository;
	}

	@Override
	public String getCron() {
		return cron;
	}

	/**
	 * @return true only if every project was fetched and saved without failures or skips
	 */
	@Override
	public boolean execute(SlingshotProcessor processor) {
		long start = System.currentTimeMillis();
		try {
			List<ProjectBasicConfig> projects = getProjectsWithSlingshotConfigured();
			MDC.put(MDC_TOTAL_SELECTED, String.valueOf(projects.size()));
			log.info("[SLINGSHOT Processor] Started for {} project(s)", projects.size());

			boolean executionStatus = true;
			for (ProjectBasicConfig project : projects) {
				executionStatus &= runJobForProject(project);
			}

			log.info(
					"[SLINGSHOT Processor] Finished in {} ms with status: {}",
					System.currentTimeMillis() - start,
					executionStatus);
			return executionStatus;
		} finally {
			MDC.remove(MDC_TOTAL_SELECTED);
			MDC.remove(MDC_TOTAL_CONFIGURED);
		}
	}

	@Override
	public boolean executeSprint(String sprintId) {
		// sprint-level execution is not applicable to slingshot
		return false;
	}

	private boolean runJobForProject(ProjectBasicConfig project) {
		String basicProjectConfigId = project.getId().toHexString();
		MDC.put(MDC_PROJECT, project.getProjectName());
		boolean success = false;
		String errorMessage = null;
		try {
			JobParameters params =
					new JobParametersBuilder()
							.addString(SlingshotConstants.JOB_PARAM_PROJECT_ID, basicProjectConfigId)
							// ensures a new job instance on every run
							.addLong(SlingshotConstants.JOB_PARAM_CURRENT_TIME, System.currentTimeMillis())
							.toJobParameters();
			JobExecution jobExecution = jobLauncher.run(fetchSlingshotDataJob, params);

			long skipCount =
					jobExecution.getStepExecutions().stream().mapToLong(StepExecution::getSkipCount).sum();
			success = jobExecution.getStatus() == BatchStatus.COMPLETED && skipCount == 0;
			if (!success) {
				errorMessage =
						String.format(
								"Job status %s, %d slingshot project(s) failed",
								jobExecution.getStatus(), skipCount);
			}
			log.info(
					"Slingshot job for project {} finished with status {} ({} skipped)",
					project.getProjectName(),
					jobExecution.getStatus(),
					skipCount);
		} catch (Exception ex) {
			errorMessage = "Failed to launch slingshot job: " + ex.getMessage();
			log.error(
					"Slingshot job failed for project {} ({})",
					project.getProjectName(),
					basicProjectConfigId,
					ex);
		} finally {
			processorExecutionTraceLogService.upsertTraceLog(
					ProcessorConstants.SLINGSHOT, basicProjectConfigId, success, errorMessage);
			MDC.remove(MDC_PROJECT);
		}
		return success;
	}

	/** Selected (or all active) projects, narrowed down to those having a slingshot tool config. */
	private List<ProjectBasicConfig> getProjectsWithSlingshotConfigured() {
		Set<ObjectId> slingshotConfiguredProjectIds =
				CollectionUtils.emptyIfNull(
								projectToolConfigRepository.findByToolName(ProcessorConstants.SLINGSHOT))
						.stream()
						.map(ProjectToolConfig::getBasicProjectConfigId)
						.filter(Objects::nonNull)
						.collect(Collectors.toSet());

		return getSelectedProjects().stream()
				.filter(project -> slingshotConfiguredProjectIds.contains(project.getId()))
				.toList();
	}

	private List<ProjectBasicConfig> getSelectedProjects() {
		List<ProjectBasicConfig> allProjects =
				List.copyOf(CollectionUtils.emptyIfNull(projectConfigRepository.findActiveProjects(false)));
		MDC.put(MDC_TOTAL_CONFIGURED, String.valueOf(allProjects.size()));

		List<String> selectedProjectsBasicIds = getProjectsBasicConfigIds();
		// selection applies to this run only; clear it as soon as it has been read
		clearSelectedBasicProjectConfigIds();
		if (CollectionUtils.isEmpty(selectedProjectsBasicIds)) {
			return allProjects;
		}
		return allProjects.stream()
				.filter(project -> selectedProjectsBasicIds.contains(project.getId().toHexString()))
				.toList();
	}

	private void clearSelectedBasicProjectConfigIds() {
		setProjectsBasicConfigIds(null);
	}
}
