package com.taskforge.job.controller;

import com.taskforge.config.PostgresTestConfiguration;
import com.taskforge.job.domain.Job;
import com.taskforge.job.domain.JobType;
import com.taskforge.job.entity.JobEntity;
import com.taskforge.job.repository.JobRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.node.JsonNodeFactory;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true"
})
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
@Transactional
class JobApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void shouldRetrievePersistedJob() throws Exception {
        // Arrange: save a real job in PostgreSQL
        Instant createdAt = Instant.parse("2026-11-10T09:00:00Z");
        Clock clock = Clock.fixed(createdAt, ZoneOffset.UTC);

        var payload = JsonNodeFactory.instance.objectNode();
        payload.put("recipient", "test@example.com");

        Job job = new Job(JobType.SEND_EMAIL, payload, clock);

        jobRepository.saveAndFlush(JobEntity.fromDomain(job));
        entityManager.clear();

        // Act and Assert: retrieve it through the HTTP layer
        mockMvc.perform(get("/jobs/{id}", job.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id")
                        .value(job.getId().toString()))
                .andExpect(jsonPath("$.type").value("SEND_EMAIL"))
                .andExpect(jsonPath("$.status").value("QUEUED"))
                .andExpect(jsonPath("$.payload.recipient")
                        .value("test@example.com"))
                .andExpect(jsonPath("$.attempts").value(0))
                .andExpect(jsonPath("$.createdAt")
                        .value(createdAt.toString()));
    }

    @Test
    void shouldReturn404WhenJobDoesNotExist() throws Exception {
        UUID missingId = UUID.randomUUID();

        mockMvc.perform(get("/jobs/{id}", missingId))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldCreateAndPersistJob() throws Exception {
        // Arrange
        String requestBody = """
            {
                "type": "SEND_EMAIL",
                "payload": {
                    "recipient": "test@example.com"
                }
            }
            """;

        // Act
        var result = mockMvc.perform(post("/jobs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("SEND_EMAIL"))
                .andExpect(jsonPath("$.status").value("QUEUED"))
                .andExpect(jsonPath("$.payload.recipient")
                        .value("test@example.com"))
                .andExpect(jsonPath("$.attempts").value(0))
                .andReturn();

        // Assert: check the Location header
        String location = result.getResponse().getHeader("Location");

        assertThat(location).isNotNull().startsWith("/jobs/");

        UUID id = UUID.fromString(
                location.substring("/jobs/".length())
        );

        // Ensure the database receives the changes before reading them
        entityManager.flush();
        entityManager.clear();

        JobEntity persisted = jobRepository.findById(id)
                .orElseThrow();

        assertThat(persisted.getType()).isEqualTo(JobType.SEND_EMAIL);
        assertThat(persisted.getStatus())
                .isEqualTo(com.taskforge.job.domain.JobStatus.QUEUED);
        assertThat(persisted.getPayload().get("recipient").asText())
                .isEqualTo("test@example.com");
        assertThat(persisted.getAttempts()).isZero();
        assertThat(persisted.getCreatedAt()).isNotNull();
    }

    @Test
    void shouldReturn400WhenJobIdIsInvalid() throws Exception {
        mockMvc.perform(get("/jobs/{id}", "not-a-uuid"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldReturnRequestedPageInCreationTimeOrder() throws Exception {
        // Arrange: keep the test dataset predictable
        jobRepository.deleteAllInBatch();
        entityManager.clear();

        Instant baseTime = Instant.parse("2026-11-10T09:00:00Z");

        var payload = JsonNodeFactory.instance.objectNode();
        payload.put("recipient", "test@example.com");

        Job oldest = new Job(
                JobType.SEND_EMAIL,
                payload,
                Clock.fixed(baseTime, ZoneOffset.UTC)
        );

        Job middle = new Job(
                JobType.SEND_EMAIL,
                payload,
                Clock.fixed(baseTime.plusSeconds(60), ZoneOffset.UTC)
        );

        Job newest = new Job(
                JobType.SEND_EMAIL,
                payload,
                Clock.fixed(baseTime.plusSeconds(120), ZoneOffset.UTC)
        );

        // Insert in a different order from the expected result
        jobRepository.saveAndFlush(JobEntity.fromDomain(middle));
        jobRepository.saveAndFlush(JobEntity.fromDomain(oldest));
        jobRepository.saveAndFlush(JobEntity.fromDomain(newest));
        entityManager.clear();

        // Act and Assert: first page, oldest first
        mockMvc.perform(get("/jobs")
                        .param("page", "0")
                        .param("size", "2")
                        .param("sort", "createdAt,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].id")
                        .value(oldest.getId().toString()))
                .andExpect(jsonPath("$.content[1].id")
                        .value(middle.getId().toString()))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));

        // Second page contains the remaining job
        mockMvc.perform(get("/jobs")
                        .param("page", "1")
                        .param("size", "2")
                        .param("sort", "createdAt,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id")
                        .value(newest.getId().toString()))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));
    }

    @Test
    void shouldOrderJobsByIdWhenCreationTimesMatch() throws Exception {
        // Arrange
        jobRepository.deleteAllInBatch();
        entityManager.clear();

        Clock clock = Clock.fixed(
                Instant.parse("2026-11-10T09:00:00Z"),
                ZoneOffset.UTC
        );

        var payload = JsonNodeFactory.instance.objectNode();
        payload.put("recipient", "test@example.com");

        Job first = new Job(JobType.SEND_EMAIL, payload, clock);
        Job second = new Job(JobType.SEND_EMAIL, payload, clock);

        jobRepository.saveAndFlush(JobEntity.fromDomain(first));
        jobRepository.saveAndFlush(JobEntity.fromDomain(second));
        entityManager.clear();

        // Canonical UUID strings let us determine the expected ID order
        String firstId = first.getId().toString();
        String secondId = second.getId().toString();

        String higherId = firstId.compareTo(secondId) > 0
                ? firstId : secondId;

        String lowerId = firstId.compareTo(secondId) > 0
                ? secondId : firstId;

        // Act and Assert: default descending order
        mockMvc.perform(get("/jobs")
                        .param("page", "0")
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(higherId))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2));

        mockMvc.perform(get("/jobs")
                        .param("page", "1")
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(lowerId));
    }

    @Test
    void shouldReturnEmptyPageWhenNoJobsExist() throws Exception {
        jobRepository.deleteAllInBatch();
        entityManager.clear();

        mockMvc.perform(get("/jobs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.totalPages").value(0));
    }

    @Test
    void shouldReturnEmptyContentWhenPageIsOutOfRange() throws Exception {
        // Arrange: one job means one available page
        jobRepository.deleteAllInBatch();
        entityManager.clear();

        var payload = JsonNodeFactory.instance.objectNode();
        payload.put("recipient", "test@example.com");

        Job job = new Job(JobType.SEND_EMAIL, payload);

        jobRepository.saveAndFlush(JobEntity.fromDomain(job));
        entityManager.clear();

        // Act and Assert: request the sixth page
        mockMvc.perform(get("/jobs")
                        .param("page", "5")
                        .param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.page").value(5))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1));
    }

    @Test
    void shouldReturnNewestJobsFirstByDefault() throws Exception {
        // Arrange
        jobRepository.deleteAllInBatch();
        entityManager.clear();

        Instant baseTime = Instant.parse("2026-11-10T09:00:00Z");

        var payload = JsonNodeFactory.instance.objectNode();
        payload.put("recipient", "test@example.com");

        Job oldest = new Job(
                JobType.SEND_EMAIL,
                payload,
                Clock.fixed(baseTime, ZoneOffset.UTC)
        );

        Job newest = new Job(
                JobType.SEND_EMAIL,
                payload,
                Clock.fixed(baseTime.plusSeconds(60), ZoneOffset.UTC)
        );

        jobRepository.saveAndFlush(JobEntity.fromDomain(oldest));
        jobRepository.saveAndFlush(JobEntity.fromDomain(newest));
        entityManager.clear();

        // Act and Assert: omit sort to exercise the default
        mockMvc.perform(get("/jobs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].id")
                        .value(newest.getId().toString()))
                .andExpect(jsonPath("$.content[1].id")
                        .value(oldest.getId().toString()))
                .andExpect(jsonPath("$.totalElements").value(2));
    }
    @Test
    void shouldReportApplicationAndDatabaseHealthy() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components.db.status").value("UP"));
    }

    @Test
    void shouldReturnRequestIdHeader() throws Exception {
        var result = mockMvc.perform(get("/jobs"))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Request-ID"))
                .andReturn();

        String requestId = result.getResponse()
                .getHeader("X-Request-ID");

        // Check that the header contains a canonical UUID
        assertThat(UUID.fromString(requestId).toString())
                .isEqualTo(requestId);
    }
}