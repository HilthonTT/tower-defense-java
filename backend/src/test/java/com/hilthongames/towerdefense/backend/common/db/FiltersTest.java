package com.hilthongames.towerdefense.backend.common.db;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class FiltersTest {
    @Test
    void whereCanFollowTheTableName() {
        Filters filters = new Filters().and("a = ?", 1).and("b = ?", 2);
        assertEquals("SELECT * FROM t WHERE a = ? AND b = ?", "SELECT * FROM t" + filters.where());
        assertArrayEquals(new Object[] {1, 2, 10}, filters.values(10));
    }

    @Test
    void noFiltersNoWhere() {
        assertEquals("", new Filters().where());
    }

    @Test
    void containsEscapesWildcards() {
        assertEquals("%50\\%\\_off%", Filters.contains("50%_off"));
    }
}
