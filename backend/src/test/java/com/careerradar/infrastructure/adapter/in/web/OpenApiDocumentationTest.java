package com.careerradar.infrastructure.adapter.in.web;

import com.careerradar.application.usecase.EvaluateJobMatchUseCase;
import com.careerradar.application.usecase.GetMetricsSummaryUseCase;
import com.careerradar.application.usecase.IngestJobsUseCase;
import com.careerradar.application.usecase.ManageApplicationsUseCase;
import com.careerradar.application.usecase.ManageCandidateProfileUseCase;
import com.careerradar.application.usecase.QueryJobsUseCase;
import com.careerradar.application.usecase.ReconcileExpiredJobsUseCase;
import com.careerradar.infrastructure.config.OpenApiConfig;
import com.careerradar.infrastructure.config.SecurityConfig;
import com.careerradar.infrastructure.config.SecurityProperties;
import org.junit.jupiter.api.Test;
import org.springdoc.core.configuration.SpringDocConfiguration;
import org.springdoc.core.properties.SpringDocConfigProperties;
import org.springdoc.core.properties.SwaggerUiConfigProperties;
import org.springdoc.core.properties.SwaggerUiOAuthProperties;
import org.springdoc.webmvc.core.configuration.SpringDocWebMvcConfiguration;
import org.springdoc.webmvc.ui.SwaggerConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {
        ProfileController.class,
        JobController.class,
        ApplicationController.class,
        MetricsController.class,
        AdminIngestionController.class
})
@Import({SecurityConfig.class, OpenApiConfig.class, GlobalExceptionHandler.class, OpenApiDocumentationTest.PropertiesConfig.class})
@ImportAutoConfiguration(classes = {
        SpringDocConfiguration.class,
        SpringDocWebMvcConfiguration.class,
        SwaggerConfig.class,
        SpringDocConfigProperties.class,
        SwaggerUiConfigProperties.class,
        SwaggerUiOAuthProperties.class
})
class OpenApiDocumentationTest {

    @TestConfiguration
    @EnableConfigurationProperties(SecurityProperties.class)
    static class PropertiesConfig {
    }

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private ManageCandidateProfileUseCase manageCandidateProfileUseCase;

    @MockitoBean
    private QueryJobsUseCase queryJobsUseCase;

    @MockitoBean
    private EvaluateJobMatchUseCase evaluateJobMatchUseCase;

    @MockitoBean
    private ManageApplicationsUseCase manageApplicationsUseCase;

    @MockitoBean
    private GetMetricsSummaryUseCase getMetricsSummaryUseCase;

    @MockitoBean
    private IngestJobsUseCase ingestJobsUseCase;

    @MockitoBean
    private ReconcileExpiredJobsUseCase reconcileExpiredJobsUseCase;

    @Test
    void shouldExposeOpenApiSpecDocumentingAllSprint4EndpointsWithoutAuth() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("CareerRadar API"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                .andExpect(jsonPath("$.paths['/api/v1/profile'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/profile'].put").exists())
                .andExpect(jsonPath("$.paths['/api/v1/profile/resume'].post").exists())
                .andExpect(jsonPath("$.paths['/api/v1/jobs'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/jobs/{id}'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/jobs/{id}/evaluate'].post").exists())
                .andExpect(jsonPath("$.paths['/api/v1/jobs/evaluate'].post").exists())
                .andExpect(jsonPath("$.paths['/api/v1/applications'].post").exists())
                .andExpect(jsonPath("$.paths['/api/v1/applications'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/applications/{id}'].patch").exists())
                .andExpect(jsonPath("$.paths['/api/v1/metrics/summary'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/admin/ingestion/trigger'].post").exists())
                .andExpect(jsonPath("$.paths['/api/v1/admin/ingestion/reconcile'].post").exists());
    }

    @Test
    void shouldExposeSwaggerUiRedirectWithoutAuth() throws Exception {
        mockMvc.perform(get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string(HttpHeaders.LOCATION, containsString("/swagger-ui/index.html")));

        mockMvc.perform(get("/v3/api-docs/swagger-config"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/v3/api-docs")));
    }
}
