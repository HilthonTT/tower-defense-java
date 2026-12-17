package com.hilthongames.towerdefense.backend.common.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import com.hilthongames.towerdefense.backend.common.Result;
import java.util.Map;
import org.junit.jupiter.api.Test;

class QueryStringTest {
    @Test
    void decodesPairs() {
        assertEquals(Map.of("search", "a b", "page", "2"), QueryString.parse("search=a+b&page=2&flag").orThrow());
    }

    @Test
    void badEscapesAreRefused() {
        assertInstanceOf(Result.Failure.class, QueryString.parse("search=%zz"));
    }

    @Test
    void pagingHasLimits() {
        Request ok = new Request(null, null, Map.of(), Map.of("page", "3", "pageSize", "50"), new byte[0]);
        assertEquals(100L, ok.paging().orThrow().offset());
        Request tooBig = new Request(null, null, Map.of(), Map.of("pageSize", "1000"), new byte[0]);
        assertInstanceOf(Result.Failure.class, tooBig.paging());
    }
}
