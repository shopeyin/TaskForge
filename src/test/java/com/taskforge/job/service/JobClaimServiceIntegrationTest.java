package com.taskforge.job.service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import com.taskforge.config.PostgresTestConfiguration;
import com.taskforge.job.domain.Job;
import com.taskforge.job.domain.JobStatus;
import com.taskforge.job.domain.JobType;
import com.taskforge.job.entity.JobEntity;
import com.taskforge.job.repository.JobRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "spring.application.name=taskforge-claim-test")
@Import(PostgresTestConfiguration.class)
class JobClaimServiceIntegrationTest {

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private JobClaimService jobClaimService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private JobProcessor jobProcessor;


    @Test
    void skipsReportLockedByAnotherClaim() {
        var payload = JsonMapper.builder().build().readTree("""
            {"amountsInPence": [1250, 750, 500]}
            """);
        var job = new Job(JobType.GENERATE_REPORT, payload);
        jobRepository.save(JobEntity.fromDomain(job));

        var transaction = new TransactionTemplate(transactionManager);

        transaction.executeWithoutResult(status -> {
            var supportedTypes = Set.of(JobType.GENERATE_REPORT);

            var firstClaim = jobClaimService.claimNextJob(supportedTypes);
            assertThat(firstClaim.map(Job::getId)).contains(job.getId());

            var secondClaim = CompletableFuture
                    .supplyAsync(() -> jobClaimService.claimNextJob(supportedTypes))
                    .orTimeout(5, TimeUnit.SECONDS)
                    .join();

            assertThat(secondClaim).isEmpty();
        });

        var persistedJob = jobRepository.findById(job.getId()).orElseThrow();
        assertThat(persistedJob.getStatus()).isEqualTo(JobStatus.PROCESSING);
        assertThat(persistedJob.getAttempts()).isEqualTo(1);
    }


    @Autowired
    private JobOutcomeService outcomeService;

    @Test
    void persistsCompletionForProcessingJob() {
        var payload = JsonMapper.builder().build().readTree("""
            {"to": "user@example.com"}
            """);
        var job = new Job(JobType.SEND_EMAIL, payload);
        job.startProcessing();
        jobRepository.save(JobEntity.fromDomain(job));

        try {
            outcomeService.complete(job.getId());

            var persistedJob = jobRepository.findById(job.getId()).orElseThrow();
            assertThat(persistedJob.getStatus()).isEqualTo(JobStatus.COMPLETED);
            assertThat(persistedJob.getCompletedAt()).isNotNull();
            assertThat(persistedJob.getAttempts()).isEqualTo(1);
        } finally {
            jobRepository.deleteById(job.getId());
        }
    }


    @Test
    void persistsFailureForProcessingJob() {
        var payload = JsonMapper.builder().build().readTree("{}");
        var job = new Job(JobType.SEND_EMAIL, payload);
        job.startProcessing();
        jobRepository.save(JobEntity.fromDomain(job));

        try {
            outcomeService.fail(job.getId());

            var persistedJob = jobRepository.findById(job.getId()).orElseThrow();
            assertThat(persistedJob.getStatus()).isEqualTo(JobStatus.FAILED);
            assertThat(persistedJob.getAttempts()).isEqualTo(1);
            assertThat(persistedJob.getCompletedAt()).isNull();
        } finally {
            jobRepository.deleteById(job.getId());
        }
    }

    @Test
    void claimsOnlySupportedJobTypes() {
        var payload = JsonMapper.builder().build().readTree("{}");

        var report = new Job(JobType.GENERATE_REPORT, payload,
                Clock.fixed(Instant.parse("2026-01-01T09:00:00Z"), ZoneOffset.UTC));
        var email = new Job(JobType.SEND_EMAIL, payload,
                Clock.fixed(Instant.parse("2026-01-01T10:00:00Z"), ZoneOffset.UTC));

        jobRepository.save(JobEntity.fromDomain(report));
        jobRepository.save(JobEntity.fromDomain(email));

        try {
            var claimedJob = jobClaimService.claimNextJob(Set.of(JobType.SEND_EMAIL));

            assertThat(claimedJob.map(Job::getId)).contains(email.getId());

            var persistedReport = jobRepository.findById(report.getId()).orElseThrow();
            assertThat(persistedReport.getStatus()).isEqualTo(JobStatus.QUEUED);
        } finally {
            jobRepository.deleteAllById(List.of(report.getId(), email.getId()));
        }
    }

    @Test
    void persistsScheduledRetryForProcessingJob() {
        var payload = JsonMapper.builder().build().readTree("{}");
        var job = new Job(JobType.SEND_EMAIL, payload);
        job.startProcessing();
        jobRepository.save(JobEntity.fromDomain(job));

        var retryAt = Instant.parse("2030-01-01T10:00:05Z");

        try {
            outcomeService.scheduleRetry(job.getId(), retryAt);

            var restoredJob = jobRepository.findById(job.getId())
                    .orElseThrow()
                    .toDomain(Clock.systemUTC());

            assertThat(restoredJob.getStatus()).isEqualTo(JobStatus.QUEUED);
            assertThat(restoredJob.getNextAttemptAt()).isEqualTo(retryAt);
            assertThat(restoredJob.getAttempts()).isEqualTo(1);
        } finally {
            jobRepository.deleteById(job.getId());
        }
    }

    @Test
    void skipsFutureRetryAndClaimsDueRetry() {
        var payload = JsonMapper.builder().build().readTree("{}");
        var futureJob = new Job(JobType.SEND_EMAIL, payload);
        var dueJob = new Job(JobType.SEND_EMAIL, payload);
        var supportedTypes = Set.of(JobType.SEND_EMAIL);
        var now = Instant.now();

        try {
            futureJob.startProcessing();
            jobRepository.save(JobEntity.fromDomain(futureJob));
            outcomeService.scheduleRetry(
                    futureJob.getId(), now.plusSeconds(3600));

            assertThat(jobClaimService.claimNextJob(supportedTypes)).isEmpty();

            dueJob.startProcessing();
            jobRepository.save(JobEntity.fromDomain(dueJob));
            outcomeService.scheduleRetry(
                    dueJob.getId(), now.minusSeconds(3600));

            var claimedJob = jobClaimService.claimNextJob(supportedTypes)
                    .orElseThrow();

            assertThat(claimedJob.getId()).isEqualTo(dueJob.getId());
            assertThat(claimedJob.getStatus()).isEqualTo(JobStatus.PROCESSING);
            assertThat(claimedJob.getAttempts()).isEqualTo(2);
        } finally {
            jobRepository.deleteAllById(List.of(futureJob.getId(), dueJob.getId()));
        }
    }
}