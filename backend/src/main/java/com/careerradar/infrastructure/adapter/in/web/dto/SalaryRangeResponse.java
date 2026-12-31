package com.careerradar.infrastructure.adapter.in.web.dto;

import com.careerradar.domain.model.vo.Currency;
import com.careerradar.domain.model.vo.SalaryRange;

import java.math.BigDecimal;

public record SalaryRangeResponse(
        BigDecimal min,
        BigDecimal max,
        Currency currency
) {
    public static SalaryRangeResponse from(SalaryRange salaryRange) {
        if (salaryRange == null) {
            return null;
        }
        return new SalaryRangeResponse(
                salaryRange.min(),
                salaryRange.max(),
                salaryRange.currency()
        );
    }
}
