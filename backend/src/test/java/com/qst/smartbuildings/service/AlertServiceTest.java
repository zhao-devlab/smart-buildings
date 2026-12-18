package com.qst.smartbuildings.service;

import com.qst.smartbuildings.util.cache.MemoryCacheStore;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AlertServiceTest {

    @Test
    void alertStatsUsesSingleAggregateQuery() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForMap(anyString())).thenReturn(Map.of(
                "today_warn", 1L,
                "today_alarm", 2L,
                "total_warn", 3L,
                "total_alarm", 4L,
                "unhandled", 5L
        ));

        AlertService service = new AlertService(jdbc, new MemoryCacheStore());
        Map<String, Object> stats = service.alertStats(null);

        assertEquals(1L, ((Number) stats.get("todayWarn")).longValue());
        assertEquals(2L, ((Number) stats.get("todayAlarm")).longValue());
        assertEquals(3L, ((Number) stats.get("totalWarn")).longValue());
        assertEquals(4L, ((Number) stats.get("totalAlarm")).longValue());
        assertEquals(5L, ((Number) stats.get("unhandled")).longValue());
        verify(jdbc, times(1)).queryForMap(anyString());

        // 第二次命中缓存，不再查询数据库
        service.alertStats(null);
        verify(jdbc, times(1)).queryForMap(anyString());

        // 清理缓存后重新查询
        service.clearStatsCache();
        service.alertStats(null);
        verify(jdbc, times(2)).queryForMap(anyString());
    }
}
