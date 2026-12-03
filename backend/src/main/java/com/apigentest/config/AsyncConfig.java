package com.apigentest.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

/**
 * 异步任务配置：AI 生成任务与执行任务使用独立线程池，避免阻塞 Web 请求
 */
@Configuration
@EnableAsync
public class AsyncConfig {

    @Bean("generationExecutor")
    public Executor generationExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(50);
        executor.setThreadNamePrefix("gen-");
        executor.initialize();
        return executor;
    }

    @Bean("executionExecutor")
    public Executor executionExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(50);
        executor.setThreadNamePrefix("exec-");
        executor.initialize();
        return executor;
    }

    /**
     * UI 执行独立线程池：容量固定为 1，浏览器串行执行，
     * 避免浏览器进程占用影响接口执行的并发能力
     */
    @Bean("uiExecutionExecutor")
    public Executor uiExecutionExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(20);
        executor.setThreadNamePrefix("ui-exec-");
        executor.initialize();
        return executor;
    }
}
