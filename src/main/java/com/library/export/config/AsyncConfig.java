package com.library.export.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

/**
 * Background worker pool. The export runs here so it is NOT bounded by any
 * HTTP request / Apache timeout -- the controller returns a job ID instantly
 * and the work continues on these threads with effectively unlimited time.
 * @EnableScheduling powers the hourly FileCleanupJob sweep.
 */
@Configuration
@EnableAsync
@EnableScheduling
public class AsyncConfig {

    @Bean(name = "exportExecutor")
    public Executor exportExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        // A small pool: exports are heavy and I/O bound. Tune to taste.
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(50);
        executor.setThreadNamePrefix("export-worker-");
        executor.initialize();
        return executor;
    }
}
