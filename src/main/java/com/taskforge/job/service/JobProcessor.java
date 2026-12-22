package com.taskforge.job.service;
import com.taskforge.job.handler.RetryableJobException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.taskforge.job.domain.JobType;
import com.taskforge.job.handler.JobHandler;
import org.springframework.stereotype.Service;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Service
public class JobProcessor {

    private static final long RETRY_DELAY_SECONDS = 5;

    private final Counter completedJobs;
    private final Counter retriedJobs;
    private final Counter failedJobs;

    private final JobClaimService claimService;
    private final JobOutcomeService outcomeService;
    private final Map<JobType, JobHandler> handlersByType =
            new EnumMap<>(JobType.class);

    private static final Logger log = LoggerFactory.getLogger(JobProcessor.class);

    public JobProcessor(JobClaimService claimService, List<JobHandler> handlers,JobOutcomeService outcomeService,MeterRegistry meterRegistry) {
        this.claimService = claimService;
        this.outcomeService = outcomeService;
        this.completedJobs = meterRegistry.counter("taskforge.jobs.outcomes", "outcome", "completed");
        this.retriedJobs = meterRegistry.counter("taskforge.jobs.outcomes", "outcome", "retried");
        this.failedJobs = meterRegistry.counter("taskforge.jobs.outcomes", "outcome", "failed");

        for (JobHandler handler : handlers) {
            JobType type = handler.getType();
            if (handlersByType.putIfAbsent(type, handler) != null) {
                throw new IllegalStateException(
                        "Multiple job handlers registered for " + type);
            }
        }
    }

    public void processNextJob() {

        claimService.claimNextJob(handlersByType.keySet()).ifPresent(job -> {
            JobHandler handler = handlersByType.get(job.getType());
            if (handler == null) {
                throw new IllegalStateException(
                        "No job handler registered for " + job.getType());
            }

            try {
                handler.handle(job.getPayload());
            } catch (RuntimeException exception) {
                log.atWarn()
                        .addKeyValue("jobId", job.getId())
                        .addKeyValue("jobType", job.getType())
                        .addKeyValue("attempt", job.getAttempts())
                        .setCause(exception)
                        .log("Job handler failed");

                if (exception instanceof RetryableJobException && job.hasAttemptsRemaining()) {
                    Instant retryAt = Instant.now().plusSeconds(RETRY_DELAY_SECONDS);
                    outcomeService.scheduleRetry(job.getId(), retryAt);
                    retriedJobs.increment();
                } else {
                    outcomeService.fail(job.getId());
                    failedJobs.increment();
                }

                return;
            }

            outcomeService.complete(job.getId());
            completedJobs.increment();
        });
    }
}