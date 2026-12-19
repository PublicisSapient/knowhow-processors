package com.publicissapient.kpidashboard.slingshot.jobs;

import static com.publicissapient.kpidashboard.slingshot.support.SlingshotFixtures.projectDto;
import static com.publicissapient.kpidashboard.slingshot.support.SlingshotFixtures.snapshot;
import static com.publicissapient.kpidashboard.slingshot.support.SlingshotFixtures.toolConfig;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.bson.types.ObjectId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.StepExecution;
import org.springframework.batch.core.launch.support.TaskExecutorJobLauncher;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.repository.support.JobRepositoryFactoryBean;
import org.springframework.batch.item.Chunk;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.test.util.ReflectionTestUtils;

import com.publicissapient.kpidashboard.common.model.processortool.ProcessorToolConnection;
import com.publicissapient.kpidashboard.slingshot.constant.SlingshotConstants;
import com.publicissapient.kpidashboard.slingshot.exception.SlingshotException;
import com.publicissapient.kpidashboard.slingshot.listener.SlingshotSkipListener;
import com.publicissapient.kpidashboard.slingshot.model.SlingshotProjectSnapshot;
import com.publicissapient.kpidashboard.slingshot.processor.SlingshotProjectProcessor;
import com.publicissapient.kpidashboard.slingshot.reader.SlingshotToolConfigReader;
import com.publicissapient.kpidashboard.slingshot.writer.SlingshotProjectWriter;

/** Runs the real step on an in-memory job repository to verify its chunking and fault tolerance. */
@ExtendWith(MockitoExtension.class)
@DisplayName("SlingshotProcessorJob Tests")
class SlingshotProcessorJobTest {

	@Mock private SlingshotToolConfigReader reader;
	@Mock private SlingshotProjectProcessor processor;
	@Mock private SlingshotProjectWriter writer;
	@Mock private SlingshotSkipListener skipListener;

	private final ObjectId basicProjectConfigId = new ObjectId();
	private final List<List<SlingshotProjectSnapshot>> writtenChunks = new ArrayList<>();

	private EmbeddedDatabase database;
	private JdbcTransactionManager transactionManager;
	private JobRepository jobRepository;
	private TaskExecutorJobLauncher jobLauncher;

	@BeforeEach
	void setUp() throws Exception {
		database =
				new EmbeddedDatabaseBuilder()
						.generateUniqueName(true)
						.setType(EmbeddedDatabaseType.H2)
						.addScript("classpath:org/springframework/batch/core/schema-h2.sql")
						.build();
		transactionManager = new JdbcTransactionManager(database);
		JobRepositoryFactoryBean repositoryFactory = new JobRepositoryFactoryBean();
		repositoryFactory.setDataSource(database);
		repositoryFactory.setTransactionManager(transactionManager);
		repositoryFactory.afterPropertiesSet();
		jobRepository = repositoryFactory.getObject();
		jobLauncher = new TaskExecutorJobLauncher();
		jobLauncher.setJobRepository(jobRepository);
		jobLauncher.afterPropertiesSet();
	}

	@AfterEach
	void tearDown() {
		database.shutdown();
	}

	private Job job(int chunkSize) {
		SlingshotProcessorJob jobConfig =
				new SlingshotProcessorJob(
						jobRepository, transactionManager, reader, processor, writer, skipListener);
		ReflectionTestUtils.setField(jobConfig, "chunkSize", chunkSize);
		return jobConfig.fetchSlingshotDataJob();
	}

	private JobExecution run(Job job) throws Exception {
		return jobLauncher.run(
				job,
				new JobParametersBuilder()
						.addString(SlingshotConstants.JOB_PARAM_PROJECT_ID, basicProjectConfigId.toHexString())
						.toJobParameters());
	}

	private ProcessorToolConnection toolConfigFor(String slingshotProjectId) {
		return toolConfig(basicProjectConfigId, new ObjectId(), slingshotProjectId);
	}

	private void recordWrittenChunks() {
		doAnswer(
						invocation -> {
							Chunk<SlingshotProjectSnapshot> chunk = invocation.getArgument(0);
							writtenChunks.add(List.copyOf(chunk.getItems()));
							return null;
						})
				.when(writer)
				.write(any());
	}

	@Test
	@DisplayName("Should skip a project whose fetch fails, without retrying it, and write the rest")
	void job_OneProjectFails_SkipsItAndWritesTheRest() throws Exception {
		ProcessorToolConnection first = toolConfigFor("project-1");
		ProcessorToolConnection failing = toolConfigFor("project-2");
		ProcessorToolConnection third = toolConfigFor("project-3");
		SlingshotProjectSnapshot firstSnapshot = snapshot(projectDto("project-1", "one"));
		SlingshotProjectSnapshot thirdSnapshot = snapshot(projectDto("project-3", "three"));
		SlingshotException failure = new SlingshotException("GET /projects/project-2 failed: HTTP 500");
		when(reader.read()).thenReturn(first, failing, third, null);
		when(processor.process(first)).thenReturn(firstSnapshot);
		when(processor.process(failing)).thenThrow(failure);
		when(processor.process(third)).thenReturn(thirdSnapshot);
		recordWrittenChunks();
		Job job = job(10);

		JobExecution execution = run(job);

		assertEquals(SlingshotConstants.JOB_NAME, job.getName());
		assertEquals(BatchStatus.COMPLETED, execution.getStatus());
		StepExecution step = execution.getStepExecutions().iterator().next();
		assertEquals("Fetch Slingshot Data", step.getStepName());
		assertEquals(3, step.getReadCount());
		assertEquals(1, step.getProcessSkipCount());
		assertEquals(2, step.getWriteCount());
		assertEquals(0, step.getRollbackCount());
		assertEquals(List.of(List.of(firstSnapshot, thirdSnapshot)), writtenChunks);
		verify(processor, times(1)).process(failing);
		verify(skipListener).onSkipInProcess(failing, failure);
	}

	@Test
	@DisplayName("Should write projects in chunks of the configured size")
	void job_ChunkSizeConfigured_WritesInChunksOfThatSize() throws Exception {
		when(reader.read())
				.thenReturn(
						toolConfigFor("project-1"),
						toolConfigFor("project-2"),
						toolConfigFor("project-3"),
						null);
		when(processor.process(any(ProcessorToolConnection.class)))
				.thenAnswer(
						invocation -> {
							ProcessorToolConnection toolConfig = invocation.getArgument(0);
							return snapshot(projectDto(toolConfig.getProjectId(), "name"));
						});
		recordWrittenChunks();

		JobExecution execution = run(job(2));

		assertEquals(BatchStatus.COMPLETED, execution.getStatus());
		assertEquals(List.of(2, 1), writtenChunks.stream().map(List::size).toList());
	}

	@Test
	@DisplayName("Should fail the job instead of skipping when saving to the database fails")
	void job_WriterFails_FailsTheJob() throws Exception {
		ProcessorToolConnection toolConfig = toolConfigFor("project-1");
		when(reader.read()).thenReturn(toolConfig, (ProcessorToolConnection) null);
		when(processor.process(toolConfig)).thenReturn(snapshot(projectDto("project-1", "one")));
		doThrow(new DataAccessResourceFailureException("mongo down")).when(writer).write(any());

		JobExecution execution = run(job(10));

		assertEquals(BatchStatus.FAILED, execution.getStatus());
		assertInstanceOf(
				DataAccessResourceFailureException.class,
				NestedExceptionUtils.getMostSpecificCause(execution.getAllFailureExceptions().get(0)));
		verifyNoInteractions(skipListener);
	}
}
