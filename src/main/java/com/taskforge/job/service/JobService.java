package com.taskforge.job.service;

import com.taskforge.job.domain.Job;
import com.taskforge.job.dto.CreateJobRequest;
import com.taskforge.job.dto.JobResponse;
import com.taskforge.job.entity.JobEntity;
import com.taskforge.job.exception.JobNotFoundException;
import com.taskforge.job.repository.JobRepository;
import org.springframework.stereotype.Service;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class JobService {

    private final JobRepository jobRepository;

    public JobService(JobRepository jobRepository) {
        this.jobRepository = jobRepository;
    }
    @Transactional
    public JobResponse createJob(CreateJobRequest request) {

        Job job = new Job(
                request.type(),
                request.payload()
        );

        JobEntity entity = JobEntity.fromDomain(job);

        JobEntity savedEntity = jobRepository.save(entity);

        return toResponse(savedEntity);
    }


    @Transactional(readOnly = true)
    public JobResponse getJob(UUID id) {
        JobEntity entity = jobRepository.findById(id)
                .orElseThrow(() -> new JobNotFoundException(id));

        return toResponse(entity);
    }

    private JobResponse toResponse(JobEntity entity) {
        return new JobResponse(
                entity.getId(),
                entity.getType(),
                entity.getStatus(),
                entity.getPayload(),
                entity.getAttempts(),
                entity.getCreatedAt(),
                entity.getStartedAt(),
                entity.getCompletedAt()
        );
    }

    @Transactional(readOnly = true)
    public Page<JobResponse> listJobs(Pageable pageable) {
        return jobRepository.findAll(pageable)
                .map(this::toResponse);
    }
}