package com.taskforge.job.controller;

import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.domain.Page;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static org.mockito.Mockito.verify;
import com.taskforge.job.domain.JobStatus;
import com.taskforge.job.domain.JobType;
import com.taskforge.job.dto.JobResponse;
import com.taskforge.job.exception.JobNotFoundException;
import com.taskforge.job.service.JobService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.node.JsonNodeFactory;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import java.util.List;

import java.time.Instant;
import java.util.UUID;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(JobController.class)
class JobControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JobService jobService;

    @Test
    void shouldReturnJobWhenIdExists() throws Exception {
        // Arrange
        UUID id = UUID.randomUUID();
        Instant createdAt = Instant.parse("2026-11-10T09:00:00Z");

        var payload = JsonNodeFactory.instance.objectNode();
        payload.put("recipient", "test@example.com");

        JobResponse response = new JobResponse(
                id,
                JobType.SEND_EMAIL,
                JobStatus.QUEUED,
                payload,
                0,
                createdAt,
                null,
                null
        );

        when(jobService.getJob(id)).thenReturn(response);

        // Act and Assert
        mockMvc.perform(get("/jobs/{id}", id))
                .andExpect(status().isOk())
                .andExpect(content()
                        .contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id").value(id.toString()))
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
        UUID id = UUID.randomUUID();

        when(jobService.getJob(id))
                .thenThrow(new JobNotFoundException(id));

        mockMvc.perform(get("/jobs/{id}", id))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldReturn400WhenJobIdIsInvalid() throws Exception {
        mockMvc.perform(get("/jobs/{id}", "not-a-uuid"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(jobService);
    }

    @Test
    void shouldReturnRequestedPageOfJobs() throws Exception {
        // Arrange
        UUID id = UUID.randomUUID();
        Instant createdAt = Instant.parse("2026-11-10T09:00:00Z");

        var payload = JsonNodeFactory.instance.objectNode();
        payload.put("recipient", "test@example.com");

        JobResponse response = new JobResponse(
                id,
                JobType.SEND_EMAIL,
                JobStatus.QUEUED,
                payload,
                0,
                createdAt,
                null,
                null
        );

        var pageable = PageRequest.of(
                1,
                1,
                Sort.by(Sort.Direction.DESC, "createdAt", "id")
        );

        var page = new PageImpl<>(
                List.of(response),
                pageable,
                3
        );

        when(jobService.listJobs(pageable)).thenReturn(page);

        // Act and Assert
        mockMvc.perform(get("/jobs")
                        .param("page", "1")
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id")
                        .value(id.toString()))
                .andExpect(jsonPath("$.content[0].type")
                        .value("SEND_EMAIL"))
                .andExpect(jsonPath("$.content[0].status")
                        .value("QUEUED"))
                .andExpect(jsonPath("$.content[0].payload.recipient")
                        .value("test@example.com"))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(3));
    }

    @Test
    void shouldUseDefaultPaginationWhenParametersAreOmitted()
            throws Exception {
        // Arrange
        var pageable = PageRequest.of(
                0,
                20,
                Sort.by(Sort.Direction.DESC, "createdAt", "id")
        );

        when(jobService.listJobs(pageable))
                .thenReturn(Page.<JobResponse>empty(pageable));

        // Act and Assert
        mockMvc.perform(get("/jobs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.totalPages").value(0));

        verify(jobService).listJobs(pageable);
    }

    @ParameterizedTest
    @CsvSource({
            "-1, 20",
            "0, 0",
            "0, -1",
            "0, 101"
    })
    void shouldReturn400ForInvalidPagination(int page, int size)
            throws Exception {
        mockMvc.perform(get("/jobs")
                        .param("page", String.valueOf(page))
                        .param("size", String.valueOf(size)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(jobService);
    }

    @Test
    void shouldSortJobsByCreationTimeAscending() throws Exception {
        // Arrange
        var pageable = PageRequest.of(
                0,
                20,
                Sort.by(Sort.Direction.ASC, "createdAt", "id")
        );

        when(jobService.listJobs(pageable))
                .thenReturn(Page.<JobResponse>empty(pageable));

        // Act and Assert
        mockMvc.perform(get("/jobs")
                        .param("sort", "createdAt,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20));

        verify(jobService).listJobs(pageable);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "status,asc",
            "createdAt,invalid",
            "createdAt",
            "createdAt,asc,extra"
    })
    void shouldReturn400ForUnsupportedSort(String sort) throws Exception {
        mockMvc.perform(get("/jobs")
                        .param("sort", sort))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(jobService);
    }

    @Test
    void shouldReturn400WhenJsonIsMalformed() throws Exception {
        String malformedJson = """
            {
                "type": "SEND_EMAIL",
                "payload":
            }
            """;

        mockMvc.perform(post("/jobs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(malformedJson))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(
                        MediaType.APPLICATION_PROBLEM_JSON
                ))
                .andExpect(jsonPath("$.title").value("Bad Request"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail")
                        .value("Request body contains malformed or unreadable JSON"))
                .andExpect(jsonPath("$.instance").value("/jobs"));

        verifyNoInteractions(jobService);
    }
}