package com.publicissapient.kpidashboard.slingshot.config.async.executor;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.task.TaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import lombok.Data;

/**
 * Task executor used by {@code @Async} work. The TaskScheduler needed by ProcessorJobExecutor is
 * already provided by knowhow-common (TaskSchedulerConfiguration), so none is defined here.
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "spring.task.execution")
public class TaskExecutionConfig {

	private String threadNamePrefix = "task-";

	private final Pool pool = new Pool();

	@Data
	public static class Pool {
		private int coreSize = 2;
		private int maxSize = 8;
		private int queueCapacity = 100;
	}

	/**
	 * Not named {@code taskExecutor}: Spring Batch uses a bean of that name for its job launcher,
	 * which would make job launches asynchronous. The processor executor reads the job status right
	 * after launching, so launches must stay synchronous.
	 */
	@Bean
	@Primary
	public TaskExecutor slingshotTaskExecutor() {
		ThreadPoolTaskExecutor threadPoolTaskExecutor = new ThreadPoolTaskExecutor();
		threadPoolTaskExecutor.setCorePoolSize(pool.getCoreSize());
		threadPoolTaskExecutor.setMaxPoolSize(pool.getMaxSize());
		threadPoolTaskExecutor.setQueueCapacity(pool.getQueueCapacity());
		threadPoolTaskExecutor.setThreadNamePrefix(threadNamePrefix);
		threadPoolTaskExecutor.initialize();
		return threadPoolTaskExecutor;
	}
}
