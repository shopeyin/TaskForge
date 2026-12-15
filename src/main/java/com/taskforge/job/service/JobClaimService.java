package com.taskforge.job.service;

import com.taskforge.job.domain.Job;
import com.taskforge.job.repository.JobRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.taskforge.job.domain.JobType;
import java.util.Set;
import java.time.Clock;
import java.util.Optional;

@Service
public class JobClaimService {

    private final JobRepository jobRepository;

    public JobClaimService(JobRepository jobRepository) {
        this.jobRepository = jobRepository;
    }



    @Transactional
    public Optional<Job> claimNextJob(Set<JobType> supportedTypes) {
        if (supportedTypes.isEmpty()) {
            return Optional.empty();
        }

        var typeNames = supportedTypes.stream()
                .map(JobType::name)
                .toList();

        return jobRepository.findNextQueuedJobForUpdate(typeNames)
                .map(entity -> {
                    Job job = entity.toDomain(Clock.systemUTC());
                    job.startProcessing();
                    entity.applyProcessingState(job);
                    return job;
                });
    }
}