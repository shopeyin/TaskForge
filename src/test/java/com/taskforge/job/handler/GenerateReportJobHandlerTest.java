package com.taskforge.job.handler;

import com.taskforge.job.domain.JobType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(OutputCaptureExtension.class)
class GenerateReportJobHandlerTest {

    @Test
    void handlesReportJobsAndLogsTheirPayload(CapturedOutput output) {
        var handler = new GenerateReportJobHandler();
        var payload = JsonMapper.builder().build().readTree("""
                {"reportId":"monthly-sales"}
                """);

        assertThat(handler.getType()).isEqualTo(JobType.GENERATE_REPORT);

        handler.handle(payload);

        assertThat(output.getOut())
                .contains("Handled GENERATE_REPORT with payload " + payload);
    }
}