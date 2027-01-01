package com.careerradar.infrastructure.adapter.in.web;

import com.careerradar.application.dto.IngestionSummary;
import com.careerradar.application.dto.ReconciliationSummary;
import com.careerradar.application.dto.SourceIngestionResult;
import com.careerradar.application.usecase.IngestJobsUseCase;
import com.careerradar.application.usecase.ReconcileExpiredJobsUseCase;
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

    @Mock
    private ReconcileExpiredJobsUseCase reconcileExpiredJobsUseCase;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        AdminIngestionController controller = new AdminIngestionController(ingestJobsUseCase, reconcileExpiredJobsUseCase);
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
                12,
                7,
                3,
                2,
                0,
                List.of(new SourceIngestionResult("remotive", JobMarket.INTERNATIONAL, 12, 7, 3, 2, 0, null))
        );
        when(ingestJobsUseCase.execute(null)).thenReturn(summary);

        mockMvc.perform(post("/api/v1/admin/ingestion/trigger"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correlationId").value("corr-123"))
                .andExpect(jsonPath("$.totalFetched").value(12))
                .andExpect(jsonPath("$.totalIngested").value(7))
                .andExpect(jsonPath("$.totalDuplicatesSkipped").value(3))
                .andExpect(jsonPath("$.totalSkippedClosedOrExpired").value(2))
                .andExpect(jsonPath("$.sources[0].source").value("remotive"))
                .andExpect(jsonPath("$.sources[0].skippedClosedOrExpired").value(2));
    }

    @Test
    void shouldTriggerReconciliationAndReturnSummary() throws Exception {
        Instant now = Instant.parse("2026-03-16T12:00:00Z");
        ReconciliationSummary summary = new ReconciliationSummary(
                "corr-rec-1",
                now,
                now.plusSeconds(5),
                20,
                4,
                3,
                11,
                2,
                0
        );
        when(reconcileExpiredJobsUseCase.execute("github-issues-br", true, 50)).thenReturn(summary);

        mockMvc.perform(post("/api/v1/admin/ingestion/reconcile")
                        .param("source", "github-issues-br")
                        .param("checkLiveUrls", "true")
                        .param("limit", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correlationId").value("corr-rec-1"))
                .andExpect(jsonPath("$.totalChecked").value(20))
                .andExpect(jsonPath("$.totalArchived").value(7))
                .andExpect(jsonPath("$.archivedByValidityPolicy").value(4))
                .andExpect(jsonPath("$.archivedByLiveCheck").value(3))
                .andExpect(jsonPath("$.stillOpen").value(11))
                .andExpect(jsonPath("$.unverified").value(2));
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
