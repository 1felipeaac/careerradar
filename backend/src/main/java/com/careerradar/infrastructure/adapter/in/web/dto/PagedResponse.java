package com.careerradar.infrastructure.adapter.in.web.dto;

import com.careerradar.domain.port.out.PageResult;

import java.util.List;
import java.util.function.Function;

public record PagedResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last
) {
    public static <S, T> PagedResponse<T> from(PageResult<S> source, Function<S, T> mapper) {
        List<T> mapped = source.content().stream().map(mapper).toList();
        return new PagedResponse<>(
                mapped,
                source.page(),
                source.size(),
                source.totalElements(),
                source.totalPages(),
                source.first(),
                source.last()
        );
    }
}
