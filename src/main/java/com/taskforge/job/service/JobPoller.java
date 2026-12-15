package com.taskforge.job.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "taskforge.worker.enabled", havingValue = "true")
public class JobPoller implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(JobPoller.class);

    private final JobProcessor jobProcessor;
    private final JobRecoveryService jobRecoveryService;
    private volatile boolean recoveryComplete;

    public JobPoller(
            JobProcessor jobProcessor,
            JobRecoveryService jobRecoveryService) {
        this.jobProcessor = jobProcessor;
        this.jobRecoveryService = jobRecoveryService;
    }

    @Override
    public void run(ApplicationArguments args) {
        jobRecoveryService.recoverInterruptedJobs();
        log.info("Startup job recovery finished");
        recoveryComplete = true;
    }

    @Scheduled(fixedDelay = 2000)
    public void poll() {
        if (!recoveryComplete) {
            return;
        }

        jobProcessor.processNextJob();
    }
}