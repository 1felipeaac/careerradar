package com.careerradar.domain.port.out;

import com.careerradar.domain.model.vo.JobMarket;

import java.util.List;

/**
 * Outbound port implemented by each external job board collector (GitHub Issues BR, Remotive, Greenhouse, Adzuna).
 */
public interface JobSourceClient {

    String sourceName();

    JobMarket supportedMarket();

    List<RawJobListing> fetchJobs();
}
