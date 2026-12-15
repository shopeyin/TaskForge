package com.taskforge.job.service;

import com.taskforge.job.repository.JobRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

@Service
public class JobOutcomeService {

    private final JobRepository jobRepository;

    public JobOutcomeService(JobRepository jobRepository) {
        this.jobRepository = jobRepository;
    }

    @Transactional
    public void complete(UUID jobId) {
        var entity = jobRepository.findById(jobId)
                .orElseThrow(() -> new IllegalStateException(
                        "Claimed job no longer exists: " + jobId));

        var job = entity.toDomain(Clock.systemUTC());
        job.complete();
        entity.applyCompletionState(job);
    }

    @Transactional
    public void fail(UUID jobId) {
        var entity = jobRepository.findById(jobId)
                .orElseThrow(() -> new IllegalStateException(
                        "Claimed job no longer exists: " + jobId));

        var job = entity.toDomain(Clock.systemUTC());
        job.fail();
        entity.applyFailureState(job);
    }

    @Transactional
    public void scheduleRetry(UUID jobId, Instant retryAt) {
        var entity = jobRepository.findById(jobId)
                .orElseThrow(() -> new IllegalStateException(
                        "Claimed job no longer exists: " + jobId));

        var job = entity.toDomain(Clock.systemUTC());
        job.scheduleRetry(retryAt);
        entity.applyRetryState(job);
    }
}