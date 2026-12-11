package com.assessify.dto;

import java.util.List;

/**
 * A page of rows plus the metadata the pagination controls need.
 */
public record PageSlice<T>(List<T> items, int page, int size, long total) {

    public int totalPages() {
        return size <= 0 ? 1 : (int) Math.max(1, Math.ceil((double) total / size));
    }

    public boolean hasPrevious() {
        return page > 1;
    }

    public boolean hasNext() {
        return page < totalPages();
    }
}
