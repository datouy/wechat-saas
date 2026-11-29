package com.linlituan.saas.common;

import java.util.List;

public record PageResponse<T>(List<T> content, long totalElements, int totalPages,
                              int number, int size) {
    public static <T> PageResponse<T> of(List<T> content, long totalElements, int totalPages,
                                         int number, int size) {
        return new PageResponse<>(content, totalElements, totalPages, number, size);
    }
}
