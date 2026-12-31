package com.careerradar.domain.port.out;

import com.careerradar.domain.model.vo.JobMarket;

import java.util.Map;
import java.util.UUID;

public interface JobQueryPort {

    PageResult<JobWithMatch> searchJobs(UUID candidateProfileId, String ownerKeycloakSub, JobSearchCriteria criteria);

    Map<JobMarket, Long> countJobsByMarket();
}
