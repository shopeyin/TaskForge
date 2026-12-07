package com.taskforge.job.repository;

import com.taskforge.job.domain.JobStatus;
import com.taskforge.job.entity.JobEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

import java.util.UUID;

public interface JobRepository extends JpaRepository<JobEntity, UUID> {

    @Query(value = """
        SELECT j.*
        FROM jobs j
        WHERE j.status = 'QUEUED'
          AND j.type IN (:supportedTypes)
          AND (j.next_attempt_at IS NULL OR j.next_attempt_at <= CURRENT_TIMESTAMP)
        ORDER BY j.created_at ASC, j.id ASC
        LIMIT 1
        FOR UPDATE SKIP LOCKED
        """, nativeQuery = true)
    Optional<JobEntity> findNextQueuedJobForUpdate(
            @Param("supportedTypes") List<String> supportedTypes);

    List<JobEntity> findAllByStatus(JobStatus status);
}