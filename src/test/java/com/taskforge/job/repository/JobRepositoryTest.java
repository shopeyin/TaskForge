package com.taskforge.job.repository;

import com.taskforge.config.PostgresTestConfiguration;
import com.taskforge.job.domain.Job;
import com.taskforge.job.domain.JobStatus;
import com.taskforge.job.domain.JobType;
import com.taskforge.job.entity.JobEntity;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.node.JsonNodeFactory;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true"
})
@Import(PostgresTestConfiguration.class)
@Transactional
class JobRepositoryTest {

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void shouldSaveAndRetrieveJob() {
        // Arrange
        Instant createdAt = Instant.parse("2026-11-10T09:00:00Z");
        Clock clock = Clock.fixed(createdAt, ZoneOffset.UTC);

        var payload = JsonNodeFactory.instance.objectNode();
        payload.put("recipient", "test@example.com");

        Job job = new Job(JobType.SEND_EMAIL, payload, clock);
        JobEntity entity = JobEntity.fromDomain(job);

        // Act
        jobRepository.saveAndFlush(entity);
        entityManager.clear();

        JobEntity retrieved = jobRepository.findById(job.getId())
                .orElseThrow();

        // Assert
        assertThat(retrieved.getId()).isEqualTo(job.getId());
        assertThat(retrieved.getType()).isEqualTo(JobType.SEND_EMAIL);
        assertThat(retrieved.getStatus()).isEqualTo(JobStatus.QUEUED);
        assertThat(retrieved.getPayload()).isEqualTo(payload);
        assertThat(retrieved.getAttempts()).isZero();
        assertThat(retrieved.getCreatedAt()).isEqualTo(createdAt);
        assertThat(retrieved.getStartedAt()).isNull();
        assertThat(retrieved.getCompletedAt()).isNull();
    }
}