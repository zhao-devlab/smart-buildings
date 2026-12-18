package com.qst.smartbuildings.service;

import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EquipmentAlarmServiceTest {

    private EquipmentAlarmService service(JdbcTemplate jdbc, AlertService alertService) {
        return new EquipmentAlarmService(jdbc, alertService,
                1.0, 10.8, 17.2,
                1.0, 1.0, 5, 8,
                1000, 30, 3.0);
    }

    @Test
    void towerWindOverLimitCreatesAlarm() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        AlertService alertService = mock(AlertService.class);
        when(jdbc.queryForList(anyString(), eq(331)))
                .thenReturn(List.of(Map.of("rated_moment", 400.0)));

        JSONObject props = new JSONObject();
        props.put("windSpeed", 18.0);
        props.put("moment", 300.0);

        service(jdbc, alertService).checkTower(331, props);

        verify(alertService).insertOrMergeEquipmentAlert(eq(331), eq(18.0),
                contains("塔机风速报警"), eq("1"), eq("2"), eq(300));
    }

    @Test
    void elevatorAngleOverLimitCreatesAlarm() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        AlertService alertService = mock(AlertService.class);
        when(jdbc.queryForList(anyString(), eq(360)))
                .thenReturn(List.of(Map.of("rated_weight", 1000.0, "ascending_speed", 35.0)));

        JSONObject props = new JSONObject();
        props.put("weight", 500.0);
        props.put("speed", 5.0);
        props.put("xAngle", 9.0);
        props.put("yAngle", 0.0);

        service(jdbc, alertService).checkElevator(360, props);

        verify(alertService).insertOrMergeEquipmentAlert(eq(360), eq(9.0),
                contains("升降机倾角报警"), eq("1"), eq("3"), eq(300));
    }
}
