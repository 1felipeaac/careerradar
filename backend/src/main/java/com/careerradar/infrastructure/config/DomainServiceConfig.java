package com.careerradar.infrastructure.config;

import com.careerradar.domain.service.DeterministicJobFilterService;
import com.careerradar.domain.service.JobListingValidityPolicy;
import com.careerradar.domain.service.MatchScoringPolicy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Registers pure-Java domain services as Spring beans without introducing Spring imports in domain/.
 */
@Configuration
public class DomainServiceConfig {

    @Bean
    public DeterministicJobFilterService deterministicJobFilterService(MatchingProperties properties) {
        return new DeterministicJobFilterService(
                properties.prefilter().minSkillOverlapRatio(),
                properties.prefilter().minMatchedSkills()
        );
    }

    @Bean
    public MatchScoringPolicy matchScoringPolicy() {
        return new MatchScoringPolicy();
    }

    @Bean
    public JobListingValidityPolicy jobListingValidityPolicy(IngestionProperties properties) {
        return new JobListingValidityPolicy(properties.freshness().maxJobAge());
    }
}
