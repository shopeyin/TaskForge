package com.taskforge.job.service;

import com.taskforge.job.domain.JobStatus;
import com.taskforge.job.repository.JobRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

@Service
public class JobRecoveryService {

    private final JobRepository jobRepository;

    public JobRecoveryService(JobRepository jobRepository) {
        this.jobRepository = jobRepository;
    }

    @Transactional
    public void recoverInterruptedJobs() {
        var clock = Clock.systemUTC();
        var retryAt = clock.instant();

        for (var entity : jobRepository.findAllByStatus(JobStatus.PROCESSING)) {
            var job = entity.toDomain(clock);

            if (job.hasAttemptsRemaining()) {
                job.scheduleRetry(retryAt);
                entity.applyRetryState(job);
            } else {
                job.fail();
                entity.applyFailureState(job);
            }
        }
    }
}