package com.qst.smartbuildings.util;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ParamUtilTest {

    @Test
    void clampsPagination() {
        assertEquals(1, ParamUtil.page(Map.of("page", "0")));
        assertEquals(200, ParamUtil.limit(Map.of("limit", "999")));
        assertEquals(5, ParamUtil.limit(Map.of("size", "5")));
    }

    @Test
    void readsAliasesAndNumbers() {
        assertEquals("abc", ParamUtil.str(Map.of("keyword", " abc "), "keyword", "name"));
        assertEquals(339, ParamUtil.integer(Map.of("equipmentId", "339"), "equipmentId"));
        assertNull(ParamUtil.integer(Map.of("equipmentId", ""), "equipmentId"));
    }

    @Test
    void buildsLikePattern() {
        assertEquals("%abc%", ParamUtil.like("abc"));
        assertNull(ParamUtil.like(" "));
    }
}
