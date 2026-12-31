package com.careerradar.infrastructure.adapter.in.web;

import com.careerradar.application.dto.IngestionSummary;
import com.careerradar.application.dto.SourceIngestionResult;
import com.careerradar.application.usecase.IngestJobsUseCase;
import com.careerradar.domain.exception.EntityNotFoundException;
import com.careerradar.domain.model.vo.JobMarket;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AdminIngestionControllerTest {

    @Mock
    private IngestJobsUseCase ingestJobsUseCase;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        AdminIngestionController controller = new AdminIngestionController(ingestJobsUseCase);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void shouldTriggerIngestionAndReturnSummary() throws Exception {
        Instant now = Instant.parse("2026-03-16T12:00:00Z");
        IngestionSummary summary = new IngestionSummary(
                "corr-123",
                now,
                now.plusSeconds(2),
                10,
                7,
                3,
                0,
                List.of(new SourceIngestionResult("remotive", JobMarket.INTERNATIONAL, 10, 7, 3, 0, null))
        );
        when(ingestJobsUseCase.execute(null)).thenReturn(summary);

        mockMvc.perform(post("/api/v1/admin/ingestion/trigger"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correlationId").value("corr-123"))
                .andExpect(jsonPath("$.totalFetched").value(10))
                .andExpect(jsonPath("$.totalIngested").value(7))
                .andExpect(jsonPath("$.totalDuplicatesSkipped").value(3))
                .andExpect(jsonPath("$.sources[0].source").value("remotive"));
    }

    @Test
    void shouldReturnRfc7807ProblemDetailWhenSourceNotFound() throws Exception {
        when(ingestJobsUseCase.execute("unknown-source"))
                .thenThrow(new EntityNotFoundException("JobSourceClient", "unknown-source"));

        mockMvc.perform(post("/api/v1/admin/ingestion/trigger").param("source", "unknown-source"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.errorCode").value("ENTITY_NOT_FOUND"));
    }
}
