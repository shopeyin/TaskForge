package com.taskforge.job.controller;

import com.taskforge.job.dto.JobPageResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.RequestParam;
import com.taskforge.job.dto.JobResponse;
import com.taskforge.job.dto.CreateJobRequest;
import com.taskforge.job.service.JobService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.UUID;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.net.URI;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@RestController
@RequestMapping("/jobs")
public class JobController {
    private final JobService jobService;
    private static final Logger log =
            LoggerFactory.getLogger(JobController.class);

    public JobController(JobService jobService) {
        this.jobService = jobService;
    }


    @PostMapping
    public ResponseEntity<JobResponse> createJob(@Valid @RequestBody CreateJobRequest request) {

        JobResponse response = jobService.createJob(request);

        log.atInfo()
                .addKeyValue("jobId", response.id())
                .addKeyValue("jobType", response.type())
                .log("Job created");

        URI location = URI.create("/jobs/" + response.id());

        return ResponseEntity
                .created(location)
                .body(response);
    }

    @GetMapping("/{id}")
    public ResponseEntity<JobResponse> getJob(
            @PathVariable("id") UUID id
    ) {
        JobResponse response = jobService.getJob(id);
        log.atInfo()
                .addKeyValue("jobId", response.id())
                .addKeyValue("jobType", response.type())
                .log("Job retrieved");
        return ResponseEntity.ok(response);
    }

    @GetMapping
    public ResponseEntity<JobPageResponse> listJobs(
            @RequestParam(name = "page", defaultValue = "0")
            @Min(0) int page,

            @RequestParam(name = "size", defaultValue = "20")
            @Min(1) @Max(100) int size,

            @RequestParam(name = "sort", defaultValue = "createdAt,desc")
            String sort
    ) {
        Sort.Direction direction = switch (sort) {
            case "createdAt,asc" -> Sort.Direction.ASC;
            case "createdAt,desc" -> Sort.Direction.DESC;
            default -> throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Sort must be createdAt,asc or createdAt,desc"
            );
        };

        var pageable = PageRequest.of(
                page,
                size,
                Sort.by(direction, "createdAt", "id")
        );

        Page<JobResponse> result = jobService.listJobs(pageable);

        JobPageResponse response = new JobPageResponse(
                result.getContent(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages()
        );
        log.atInfo()
                .addKeyValue("page", result.getNumber())
                .addKeyValue("size", result.getSize())
                .addKeyValue("sort", sort)
                .addKeyValue("returnedJobs", result.getNumberOfElements())
                .addKeyValue("totalJobs", result.getTotalElements())
                .log("Jobs retrieved");
        return ResponseEntity.ok(response);
    }
}