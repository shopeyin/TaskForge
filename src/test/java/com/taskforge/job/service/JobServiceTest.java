package com.taskforge.job.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import com.taskforge.job.domain.Job;
import com.taskforge.job.domain.JobStatus;
import com.taskforge.job.domain.JobType;
import com.taskforge.job.dto.JobResponse;
import com.taskforge.job.entity.JobEntity;
import com.taskforge.job.exception.JobNotFoundException;
import com.taskforge.job.repository.JobRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.node.JsonNodeFactory;
import java.util.UUID;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class JobServiceTest {

    @Mock
    private JobRepository jobRepository;

    @InjectMocks
    private JobService jobService;

    @Test
    void shouldReturnJobWhenIdExists() {
        // Arrange
        Instant createdAt = Instant.parse("2026-11-10T09:00:00Z");
        Clock clock = Clock.fixed(createdAt, ZoneOffset.UTC);

        var payload = JsonNodeFactory.instance.objectNode();
        payload.put("recipient", "test@example.com");

        Job job = new Job(JobType.SEND_EMAIL, payload, clock);
        JobEntity entity = JobEntity.fromDomain(job);

        when(jobRepository.findById(job.getId()))
                .thenReturn(Optional.of(entity));

        // Act
        JobResponse response = jobService.getJob(job.getId());

        // Assert
        assertThat(response.id()).isEqualTo(job.getId());
        assertThat(response.type()).isEqualTo(JobType.SEND_EMAIL);
        assertThat(response.status()).isEqualTo(JobStatus.QUEUED);
        assertThat(response.payload()).isEqualTo(payload);
        assertThat(response.attempts()).isZero();
        assertThat(response.createdAt()).isEqualTo(createdAt);
        assertThat(response.startedAt()).isNull();
        assertThat(response.completedAt()).isNull();
    }

    @Test
    void shouldThrowWhenJobDoesNotExist() {
        // Arrange
        UUID id = UUID.randomUUID();

        when(jobRepository.findById(id))
                .thenReturn(Optional.empty());

        // Act and Assert
        assertThatThrownBy(() -> jobService.getJob(id))
                .isInstanceOf(JobNotFoundException.class);
    }

    @Test
    void shouldReturnRequestedPageOfJobs() {
        // Arrange
        Instant createdAt = Instant.parse("2026-11-10T09:00:00Z");
        Clock clock = Clock.fixed(createdAt, ZoneOffset.UTC);

        var payload = JsonNodeFactory.instance.objectNode();
        payload.put("recipient", "test@example.com");

        Job job = new Job(JobType.SEND_EMAIL, payload, clock);
        JobEntity entity = JobEntity.fromDomain(job);

        Pageable pageable = PageRequest.of(
                1,
                1,
                Sort.by(Sort.Direction.DESC, "createdAt", "id")
        );

        Page<JobEntity> repositoryPage = new PageImpl<>(
                List.of(entity),
                pageable,
                3
        );

        when(jobRepository.findAll(pageable))
                .thenReturn(repositoryPage);

        // Act
        Page<JobResponse> result = jobService.listJobs(pageable);

        // Assert: mapped job
        assertThat(result.getContent()).hasSize(1);

        JobResponse response = result.getContent().getFirst();

        assertThat(response.id()).isEqualTo(job.getId());
        assertThat(response.type()).isEqualTo(JobType.SEND_EMAIL);
        assertThat(response.status()).isEqualTo(JobStatus.QUEUED);
        assertThat(response.payload()).isEqualTo(payload);
        assertThat(response.createdAt()).isEqualTo(createdAt);

        // Assert: pagination metadata
        assertThat(result.getNumber()).isEqualTo(1);
        assertThat(result.getSize()).isEqualTo(1);
        assertThat(result.getTotalElements()).isEqualTo(3);
        assertThat(result.getTotalPages()).isEqualTo(3);
        assertThat(result.getSort()).isEqualTo(pageable.getSort());

        verify(jobRepository).findAll(pageable);
    }

    @Test
    void shouldReturnEmptyPageWhenNoJobsExist() {
        // Arrange
        Pageable pageable = PageRequest.of(
                0,
                20,
                Sort.by(Sort.Direction.DESC, "createdAt", "id")
        );

        when(jobRepository.findAll(pageable))
                .thenReturn(Page.<JobEntity>empty(pageable));

        // Act
        Page<JobResponse> result = jobService.listJobs(pageable);

        // Assert
        assertThat(result.getContent()).isEmpty();
        assertThat(result.getNumber()).isZero();
        assertThat(result.getSize()).isEqualTo(20);
        assertThat(result.getTotalElements()).isZero();
        assertThat(result.getTotalPages()).isZero();
        assertThat(result.getSort()).isEqualTo(pageable.getSort());

        verify(jobRepository).findAll(pageable);
    }
}