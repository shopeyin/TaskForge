package com.taskforge.job.service;

import com.taskforge.job.domain.Job;
import com.taskforge.job.domain.JobType;
import com.taskforge.job.handler.JobHandler;
import com.taskforge.job.handler.RetryableJobException;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.mockito.Mockito.*;

class JobProcessorTest {

    @Test
    void runsMatchingHandlerBeforeCompletingJob() {
        var claimService = mock(JobClaimService.class);
        var outcomeService = mock(JobOutcomeService.class);
        var emailHandler = mock(JobHandler.class);
        var fileHandler = mock(JobHandler.class);

        when(emailHandler.getType()).thenReturn(JobType.SEND_EMAIL);
        when(fileHandler.getType()).thenReturn(JobType.PROCESS_FILE);

        var payload = JsonMapper.builder().build().readTree("""
                {"to": "user@example.com"}
                """);
        var job = new Job(JobType.SEND_EMAIL, payload);
        job.startProcessing();
        when(claimService.claimNextJob(Set.of(JobType.PROCESS_FILE, JobType.SEND_EMAIL)))
                .thenReturn(Optional.of(job));

        var processor = new JobProcessor(
                claimService, List.of(fileHandler, emailHandler), outcomeService,  new SimpleMeterRegistry());

        processor.processNextJob();

        var order = inOrder(emailHandler, outcomeService);
        order.verify(emailHandler).handle(payload);
        order.verify(outcomeService).complete(job.getId());
        verify(fileHandler, never()).handle(any());
    }

    @Test
    void marksJobFailedWhenHandlerThrows() {
        var claimService = mock(JobClaimService.class);
        var outcomeService = mock(JobOutcomeService.class);
        var emailHandler = mock(JobHandler.class);

        when(emailHandler.getType()).thenReturn(JobType.SEND_EMAIL);

        var payload = JsonMapper.builder().build().readTree("{}");
        var job = new Job(JobType.SEND_EMAIL, payload);
        job.startProcessing();

        when(claimService.claimNextJob(Set.of(JobType.SEND_EMAIL)))
                .thenReturn(Optional.of(job));
        doThrow(new IllegalArgumentException("Email recipient is required"))
                .when(emailHandler).handle(payload);

        var processor = new JobProcessor(
                claimService, List.of(emailHandler), outcomeService,new SimpleMeterRegistry());

        assertDoesNotThrow(processor::processNextJob);

        verify(outcomeService).fail(job.getId());
        verify(outcomeService, never()).complete(any());
    }

    @Test
    void schedulesRetryWhenHandlerThrowsRetryableException() {
        var claimService = mock(JobClaimService.class);
        var outcomeService = mock(JobOutcomeService.class);
        var handler = mock(JobHandler.class);

        when(handler.getType()).thenReturn(JobType.SEND_EMAIL);

        var payload = JsonMapper.builder().build().readTree("{}");
        var job = new Job(JobType.SEND_EMAIL, payload);
        job.startProcessing();

        when(claimService.claimNextJob(Set.of(JobType.SEND_EMAIL)))
                .thenReturn(Optional.of(job));

        doThrow(new RetryableJobException("Temporary failure"))
                .when(handler).handle(payload);

        var processor = new JobProcessor(claimService, List.of(handler), outcomeService, new SimpleMeterRegistry());

        processor.processNextJob();

        verify(outcomeService).scheduleRetry(eq(job.getId()), any(Instant.class));
        verify(outcomeService, never()).fail(any());
    }
}