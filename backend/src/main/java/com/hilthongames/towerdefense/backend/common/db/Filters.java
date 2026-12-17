package com.hilthongames.towerdefense.backend.common.db;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The optional filters of a list query, with their values in the same order as
 * the question marks.
 */
public final class Filters {
    private final List<String> conditions = new ArrayList<>();
    private final List<Object> values = new ArrayList<>();

    public Filters and(final String condition, final Object... conditionValues) {
        conditions.add(condition);
        values.addAll(Arrays.asList(conditionValues));
        return this;
    }

    /** Starts with a space, so it can follow the table name directly. */
    public String where() {
        return conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);
    }

    public Object[] values(final Object... following) {
        List<Object> all = new ArrayList<>(values);
        all.addAll(Arrays.asList(following));
        return all.toArray();
    }

    /**
     * A pattern for {@code ILIKE} that finds the text anywhere; % and _ in it are
     * ordinary characters.
     */
    public static String contains(String text) {
        return "%" + text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }
}
