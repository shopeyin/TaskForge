package com.taskforge.job.handler;

import com.taskforge.job.domain.JobType;
import tools.jackson.databind.JsonNode;

public interface JobHandler {
    JobType getType();

    void handle(JsonNode payload);
}