/*
 *   Copyright 2014 CapitalOne, LLC.
 *   Further development Copyright 2022 Sapient Corporation.
 *
 *    Licensed under the Apache License, Version 2.0 (the "License");
 *    you may not use this file except in compliance with the License.
 *    You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 *    Unless required by applicable law or agreed to in writing, software
 *    distributed under the License is distributed on an "AS IS" BASIS,
 *    WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *    See the License for the specific language governing permissions and
 *    limitations under the License.
 */

package com.publicissapient.kpidashboard.job.recommendationcalculation.listener;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

import org.bson.types.ObjectId;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobExecutionListener;
import org.springframework.batch.core.JobParameters;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;

import com.knowhow.retro.aigatewayclient.client.AiGatewayClient;
import com.knowhow.retro.aigatewayclient.client.response.aiproviders.AiProvidersResponseDTO;
import com.knowhow.retro.aigatewayclient.exception.AiGatewayInitializationException;
import com.publicissapient.kpidashboard.common.model.application.ErrorDetail;
import com.publicissapient.kpidashboard.common.model.tracelog.JobExecutionTraceLog;
import com.publicissapient.kpidashboard.common.service.JobExecutionTraceLogService;
import com.publicissapient.kpidashboard.job.constant.JobConstants;
import com.publicissapient.kpidashboard.job.recommendationcalculation.service.RecommendationProjectBatchService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Job execution listener for recommendation calculation job. */
@Slf4j
@Component
@RequiredArgsConstructor
public class RecommendationCalculationJobExecutionListener implements JobExecutionListener {

	private final RecommendationProjectBatchService projectBatchService;
	private final JobExecutionTraceLogService jobExecutionTraceLogService;
	private final AiGatewayClient aiGatewayClient;

	/**
	 * Validates AI Gateway configuration before job execution starts.
	 *
	 * @param jobExecution the job execution context
	 * @throws AiGatewayInitializationException if AI Gateway configuration is invalid
	 */
	@Override
	public void beforeJob(@NonNull JobExecution jobExecution) {
		log.info(
				"{} Validating AI Gateway configuration before job execution",
				JobConstants.LOG_PREFIX_RECOMMENDATION);

		// Validate AI Gateway configuration using the client's built-in validator
		AiProvidersResponseDTO aiProviders = aiGatewayClient.getProviders();

		if (aiProviders == null) {
			log.warn(
					"{} AI Gateway did not return its providers (the HTTP status is logged by AiGatewayClient)."
							+ " The job continues but its AI Gateway calls may fail",
					JobConstants.LOG_PREFIX_RECOMMENDATION);
			return;
		}

		log.info(
				"{} AI Gateway configuration validated successfully. Available providers: {}",
				JobConstants.LOG_PREFIX_RECOMMENDATION,
				aiProviders);
	}

	@Override
	public void afterJob(@NonNull JobExecution jobExecution) {
		log.info(
				"{} Job completed with status: {}",
				JobConstants.LOG_PREFIX_RECOMMENDATION,
				jobExecution.getStatus());
		projectBatchService.initializeBatchProcessingParametersForTheNextProcess();
		storeJobExecutionStatus(jobExecution);
	}

	private void storeJobExecutionStatus(JobExecution jobExecution) {
		JobParameters jobParameters = jobExecution.getJobParameters();
		String jobName = jobParameters.getString("jobName");
		ObjectId executionId =
				(ObjectId) Objects.requireNonNull(jobParameters.getParameter("executionId")).getValue();

		Optional<JobExecutionTraceLog> executionTraceLogOptional =
				this.jobExecutionTraceLogService.findById(executionId);
		if (executionTraceLogOptional.isPresent()) {
			JobExecutionTraceLog executionTraceLog = executionTraceLogOptional.get();
			executionTraceLog.setExecutionOngoing(false);
			executionTraceLog.setExecutionEndedAt(Instant.now());
			executionTraceLog.setExecutionSuccess(jobExecution.getStatus() == BatchStatus.COMPLETED);
			executionTraceLog.setErrorDetailList(
					jobExecution.getAllFailureExceptions().stream()
							.map(
									failureException -> {
										ErrorDetail errorDetail = new ErrorDetail();
										errorDetail.setError(failureException.getMessage());
										return errorDetail;
									})
							.toList());
			this.jobExecutionTraceLogService.updateJobExecution(executionTraceLog);
		} else {
			log.error(
					"{} Could not store job execution ending status for job with name {} and execution id {}. Job "
							+ "execution could not be found",
					JobConstants.LOG_PREFIX_RECOMMENDATION,
					jobName,
					executionId);
		}
	}
}
