package com.taskforge.job.service;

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

@SpringBootTest(properties = "spring.application.name=taskforge-recovery-test")
@Import(PostgresTestConfiguration.class)
class JobRecoveryIntegrationTest {

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private JobRecoveryService jobRecoveryService;

    @Test
    void requeuesInterruptedJobWithoutIncrementingAttempts() {
        var payload = JsonMapper.builder().build().readTree("{}");
        var job = new Job(JobType.SEND_EMAIL, payload);
        job.startProcessing();
        jobRepository.save(JobEntity.fromDomain(job));

        jobRecoveryService.recoverInterruptedJobs();

        var recovered = jobRepository.findById(job.getId()).orElseThrow();
        assertThat(recovered.getStatus()).isEqualTo(JobStatus.QUEUED);
        assertThat(recovered.getAttempts()).isEqualTo(1);
    }
}