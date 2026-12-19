package com.publicissapient.kpidashboard.slingshot.jobs;

import org.springframework.batch.core.Job;
import org.springframework.batch.core.Step;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

import com.publicissapient.kpidashboard.common.model.processortool.ProcessorToolConnection;
import com.publicissapient.kpidashboard.slingshot.constant.SlingshotConstants;
import com.publicissapient.kpidashboard.slingshot.exception.SlingshotException;
import com.publicissapient.kpidashboard.slingshot.listener.SlingshotSkipListener;
import com.publicissapient.kpidashboard.slingshot.model.SlingshotProjectSnapshot;
import com.publicissapient.kpidashboard.slingshot.processor.SlingshotProjectProcessor;
import com.publicissapient.kpidashboard.slingshot.reader.SlingshotToolConfigReader;
import com.publicissapient.kpidashboard.slingshot.writer.SlingshotProjectWriter;

import lombok.RequiredArgsConstructor;

/**
 * Single chunk-oriented step: read slingshot tool configs -> fetch project/tasks/runs from the
 * Slingshot API -> upsert into Mongo. A project whose API calls fail is skipped (and counted)
 * without affecting the remaining projects.
 */
@Configuration
@RequiredArgsConstructor
public class SlingshotProcessorJob {

	private final JobRepository jobRepository;
	private final PlatformTransactionManager transactionManager;
	private final SlingshotToolConfigReader slingshotToolConfigReader;
	private final SlingshotProjectProcessor slingshotProjectProcessor;
	private final SlingshotProjectWriter slingshotProjectWriter;
	private final SlingshotSkipListener slingshotSkipListener;

	@Value("${slingshot.chunkSize:10}")
	private int chunkSize;

	@Bean(SlingshotConstants.JOB_NAME)
	public Job fetchSlingshotDataJob() {
		return new JobBuilder(SlingshotConstants.JOB_NAME, jobRepository)
				.start(fetchSlingshotDataStep())
				.build();
	}

	private Step fetchSlingshotDataStep() {
		return new StepBuilder("Fetch Slingshot Data", jobRepository)
				.<ProcessorToolConnection, SlingshotProjectSnapshot>chunk(chunkSize, transactionManager)
				.reader(slingshotToolConfigReader)
				.processor(slingshotProjectProcessor)
				.writer(slingshotProjectWriter)
				.faultTolerant()
				.skip(SlingshotException.class)
				.skipLimit(Integer.MAX_VALUE)
				// API failures are not transactional; avoid re-calling the API for the rest of the chunk
				.noRollback(SlingshotException.class)
				.listener(slingshotSkipListener)
				.build();
	}
}
