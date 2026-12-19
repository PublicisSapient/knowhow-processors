package com.publicissapient.kpidashboard.slingshot.service;

import static com.publicissapient.kpidashboard.slingshot.support.SlingshotFixtures.projectToolConfig;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.bson.types.ObjectId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatcher;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobInstance;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.batch.core.repository.JobExecutionAlreadyRunningException;
import org.springframework.scheduling.TaskScheduler;

import com.publicissapient.kpidashboard.common.constant.ProcessorConstants;
import com.publicissapient.kpidashboard.common.constant.ProcessorType;
import com.publicissapient.kpidashboard.common.model.application.ProjectBasicConfig;
import com.publicissapient.kpidashboard.common.model.application.ProjectToolConfig;
import com.publicissapient.kpidashboard.common.repository.application.ProjectBasicConfigRepository;
import com.publicissapient.kpidashboard.common.repository.application.ProjectToolConfigRepository;
import com.publicissapient.kpidashboard.common.service.ProcessorExecutionTraceLogService;
import com.publicissapient.kpidashboard.slingshot.constant.SlingshotConstants;
import com.publicissapient.kpidashboard.slingshot.model.SlingshotProcessor;
import com.publicissapient.kpidashboard.slingshot.repository.SlingshotProcessorRepository;

@ExtendWith(MockitoExtension.class)
@DisplayName("SlingshotProcessorJobExecutor Tests")
class SlingshotProcessorJobExecutorTest {

	private static final String CRON = "0 0 1 * * ?";

	@Mock private TaskScheduler taskScheduler;
	@Mock private ProjectBasicConfigRepository projectConfigRepository;
	@Mock private ProjectToolConfigRepository projectToolConfigRepository;
	@Mock private SlingshotProcessorRepository slingshotProcessorRepository;
	@Mock private ProcessorExecutionTraceLogService traceLogService;
	@Mock private JobLauncher jobLauncher;
	@Mock private Job job;

	private final ProjectBasicConfig projectA = project("Project A");
	private final ProjectBasicConfig projectB = project("Project B");
	private final ProjectBasicConfig projectWithoutSlingshot = project("Project C");

	private SlingshotProcessorJobExecutor executor;

	@BeforeEach
	void setUp() {
		executor =
				new SlingshotProcessorJobExecutor(
						taskScheduler,
						projectConfigRepository,
						projectToolConfigRepository,
						slingshotProcessorRepository,
						traceLogService,
						jobLauncher,
						job,
						CRON);
	}

	@AfterEach
	void clearMdc() {
		MDC.clear();
	}

	private static ProjectBasicConfig project(String name) {
		ProjectBasicConfig project = new ProjectBasicConfig();
		project.setId(new ObjectId());
		project.setProjectName(name);
		return project;
	}

	private static String id(ProjectBasicConfig project) {
		return project.getId().toHexString();
	}

	private void givenActiveProjects(ProjectBasicConfig... projects) {
		when(projectConfigRepository.findActiveProjects(false)).thenReturn(List.of(projects));
	}

	private void givenSlingshotConfiguredFor(ProjectBasicConfig... projects) {
		List<ProjectToolConfig> toolConfigs = new ArrayList<>();
		for (ProjectBasicConfig project : projects) {
			toolConfigs.add(
					projectToolConfig(project.getId(), new ObjectId(), "slingshot-" + id(project)));
		}
		// a tool config that is not linked to any project must not break the selection
		toolConfigs.add(projectToolConfig(null, new ObjectId(), "orphan"));
		when(projectToolConfigRepository.findByToolName(ProcessorConstants.SLINGSHOT))
				.thenReturn(toolConfigs);
	}

	private static ArgumentMatcher<JobParameters> paramsFor(ProjectBasicConfig project) {
		return params ->
				params != null
						&& id(project).equals(params.getString(SlingshotConstants.JOB_PARAM_PROJECT_ID));
	}

	private void givenJobOutcome(ProjectBasicConfig project, BatchStatus status, long skippedProjects)
			throws Exception {
		when(jobLauncher.run(eq(job), argThat(paramsFor(project))))
				.thenAnswer(invocation -> execution(invocation.getArgument(1), status, skippedProjects));
	}

	private static JobExecution execution(
			JobParameters params, BatchStatus status, long skippedProjects) {
		JobExecution execution =
				new JobExecution(new JobInstance(1L, SlingshotConstants.JOB_NAME), 1L, params);
		execution.setStatus(status);
		execution.createStepExecution("Fetch Slingshot Data").setProcessSkipCount(skippedProjects);
		return execution;
	}

	@Test
	@DisplayName("Should expose the slingshot processor, its repository and schedule")
	void processorSettings_ReturnConfiguredValues() {
		SlingshotProcessor processor = executor.getProcessor();

		assertEquals(SlingshotConstants.PROCESSOR_NAME, processor.getProcessorName());
		assertEquals(ProcessorType.AI_DATA, processor.getProcessorType());
		assertTrue(processor.isActive());
		assertTrue(processor.isOnline());
		assertFalse(processor.isLastSuccess());
		assertSame(slingshotProcessorRepository, executor.getProcessorRepository());
		assertEquals(CRON, executor.getCron());
		assertFalse(executor.executeSprint("sprint-1"));
	}

	@Test
	@DisplayName(
			"Should run the job once per project with slingshot configured and record each success")
	void execute_ConfiguredProjects_RunsJobPerProjectAndRecordsSuccess() throws Exception {
		givenActiveProjects(projectA, projectWithoutSlingshot, projectB);
		givenSlingshotConfiguredFor(projectA, projectB);
		givenJobOutcome(projectA, BatchStatus.COMPLETED, 0);
		givenJobOutcome(projectB, BatchStatus.COMPLETED, 0);

		boolean result = executor.execute(SlingshotProcessor.prototype());

		assertTrue(result);
		ArgumentCaptor<JobParameters> params = ArgumentCaptor.forClass(JobParameters.class);
		verify(jobLauncher, times(2)).run(eq(job), params.capture());
		assertEquals(
				List.of(id(projectA), id(projectB)),
				params.getAllValues().stream()
						.map(value -> value.getString(SlingshotConstants.JOB_PARAM_PROJECT_ID))
						.toList());
		params
				.getAllValues()
				.forEach(value -> assertNotNull(value.getLong(SlingshotConstants.JOB_PARAM_CURRENT_TIME)));
		verify(traceLogService).upsertTraceLog(ProcessorConstants.SLINGSHOT, id(projectA), true, null);
		verify(traceLogService).upsertTraceLog(ProcessorConstants.SLINGSHOT, id(projectB), true, null);
		verifyNoMoreInteractions(traceLogService);
		assertNull(MDC.get("project"));
		assertNull(MDC.get("TotalSelectedProjectsForProcessing"));
		assertNull(MDC.get("TotalConfiguredProject"));
	}

	@Test
	@DisplayName("Should report failure when some slingshot projects of a run were skipped")
	void execute_JobSkippedProjects_ReturnsFalseAndRecordsFailure() throws Exception {
		givenActiveProjects(projectA);
		givenSlingshotConfiguredFor(projectA);
		givenJobOutcome(projectA, BatchStatus.COMPLETED, 2);

		assertFalse(executor.execute(SlingshotProcessor.prototype()));
		verify(traceLogService)
				.upsertTraceLog(
						ProcessorConstants.SLINGSHOT,
						id(projectA),
						false,
						"Job status COMPLETED, 2 slingshot project(s) failed");
	}

	@Test
	@DisplayName("Should report failure when the job itself fails")
	void execute_JobFailed_ReturnsFalseAndRecordsFailure() throws Exception {
		givenActiveProjects(projectA);
		givenSlingshotConfiguredFor(projectA);
		givenJobOutcome(projectA, BatchStatus.FAILED, 0);

		assertFalse(executor.execute(SlingshotProcessor.prototype()));
		verify(traceLogService)
				.upsertTraceLog(
						ProcessorConstants.SLINGSHOT,
						id(projectA),
						false,
						"Job status FAILED, 0 slingshot project(s) failed");
	}

	@Test
	@DisplayName("Should carry on with the next project when a job cannot be launched")
	void execute_LaunchFails_ContinuesWithNextProjectAndReturnsFalse() throws Exception {
		givenActiveProjects(projectA, projectB);
		givenSlingshotConfiguredFor(projectA, projectB);
		when(jobLauncher.run(eq(job), argThat(paramsFor(projectA))))
				.thenThrow(new JobExecutionAlreadyRunningException("job is already running"));
		givenJobOutcome(projectB, BatchStatus.COMPLETED, 0);

		assertFalse(executor.execute(SlingshotProcessor.prototype()));
		verify(traceLogService)
				.upsertTraceLog(
						ProcessorConstants.SLINGSHOT,
						id(projectA),
						false,
						"Failed to launch slingshot job: job is already running");
		verify(traceLogService).upsertTraceLog(ProcessorConstants.SLINGSHOT, id(projectB), true, null);
	}

	@Test
	@DisplayName("Should only run the selected projects and clear the selection for the next run")
	void execute_SelectedProjects_RunsOnlySelectionAndClearsIt() throws Exception {
		givenActiveProjects(projectA, projectB);
		givenSlingshotConfiguredFor(projectA, projectB);
		givenJobOutcome(projectB, BatchStatus.COMPLETED, 0);
		executor.setProjectsBasicConfigIds(List.of(id(projectB)));

		assertTrue(executor.execute(SlingshotProcessor.prototype()));
		verify(jobLauncher, times(1)).run(eq(job), argThat(paramsFor(projectB)));
		verifyNoMoreInteractions(jobLauncher);
		assertNull(executor.getProjectsBasicConfigIds());
	}

	@Test
	@DisplayName("Should succeed without launching anything when no project uses slingshot")
	void execute_NothingConfigured_ReturnsTrueWithoutLaunching() {
		when(projectConfigRepository.findActiveProjects(false)).thenReturn(null);
		when(projectToolConfigRepository.findByToolName(ProcessorConstants.SLINGSHOT)).thenReturn(null);

		assertTrue(executor.execute(SlingshotProcessor.prototype()));
		verifyNoInteractions(jobLauncher, traceLogService);
	}
}
