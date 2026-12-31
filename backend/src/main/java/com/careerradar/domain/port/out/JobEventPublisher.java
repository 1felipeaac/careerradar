package com.careerradar.domain.port.out;

import com.careerradar.domain.model.event.HighMatchFoundEvent;
import com.careerradar.domain.model.event.JobIngestedEvent;

public interface JobEventPublisher {

    void publishJobIngested(JobIngestedEvent event);

    void publishHighMatchFound(HighMatchFoundEvent event);
}
