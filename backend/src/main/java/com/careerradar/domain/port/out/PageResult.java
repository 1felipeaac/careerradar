package com.careerradar.domain.port.out;

import com.careerradar.domain.exception.InvalidDomainValueException;

import java.util.List;

public record PageResult<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last
) {
    public PageResult {
        content = content == null ? List.of() : List.copyOf(content);
        if (page < 0) {
            throw new InvalidDomainValueException("page must be >= 0");
        }
        if (size < 1) {
            throw new InvalidDomainValueException("size must be >= 1");
        }
        if (totalElements < 0) {
            throw new InvalidDomainValueException("totalElements must be >= 0");
        }
    }

    public static <T> PageResult<T> of(List<T> content, int page, int size, long totalElements) {
        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / size);
        boolean first = page == 0;
        boolean last = totalPages == 0 || page >= totalPages - 1;
        return new PageResult<>(content, page, size, totalElements, totalPages, first, last);
    }
}
