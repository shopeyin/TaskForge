package com.taskforge.job.handler;

import com.taskforge.job.domain.JobType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

@Component
public class GenerateReportJobHandler implements JobHandler{

    private static final Logger log =
            LoggerFactory.getLogger(GenerateReportJobHandler.class);

    @Override
    public JobType getType() {
        return JobType.GENERATE_REPORT;
    }

    @Override
    public void handle(JsonNode payload) {
        log.info("Handled {} with payload {}", getType(), payload);
    }
}
