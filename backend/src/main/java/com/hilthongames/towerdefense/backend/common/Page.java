package com.hilthongames.towerdefense.backend.common;

import java.util.List;

/** One page of a longer list. */
public record Page<T>(List<T> items, int page, int pageSize, long total, boolean hasNext) {
    public record Paging(int page, int pageSize) {
        public long offset() {
            return (page - 1L) * pageSize;
        }

        public <T> Page<T> of(List<T> items, long total) {
            return new Page<>(items, page, pageSize, total, offset() + items.size() < total);
        }
    }
}
