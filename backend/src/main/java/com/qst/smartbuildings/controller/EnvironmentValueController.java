package com.qst.smartbuildings.controller;

import com.qst.smartbuildings.entity.Result;
import com.qst.smartbuildings.service.EnvironmentAggregationService;
import com.qst.smartbuildings.service.EnvironmentService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/environmentValue")
public class EnvironmentValueController {

    private final EnvironmentService environmentService;
    private final EnvironmentAggregationService aggregationService;

    public EnvironmentValueController(EnvironmentService environmentService,
                                      EnvironmentAggregationService aggregationService) {
        this.environmentService = environmentService;
        this.aggregationService = aggregationService;
    }

    @PostMapping("/getEnvironmentInfo")
    public Result<Map<String, Object>> getEnvironmentInfo() {
        return Result.ok(environmentService.getEnvironmentInfo());
    }

    @PostMapping("/list")
    public Result<Map<String, Object>> list(@RequestBody(required = false) Map<String, Object> params) {
        return Result.ok(environmentService.list(params == null ? Map.of() : params));
    }

    @PostMapping("/dailySeries")
    public Result<List<Map<String, Object>>> dailySeries(@RequestBody(required = false) Map<String, Object> body) {
        String pointCode = body == null ? null : String.valueOf(body.getOrDefault("pointCode", "pm25"));
        int days = body == null || body.get("days") == null ? 7 : Integer.parseInt(body.get("days").toString());
        String startDate = body == null || body.get("startDate") == null ? null : body.get("startDate").toString();
        String endDate = body == null || body.get("endDate") == null ? null : body.get("endDate").toString();
        return Result.ok(environmentService.dailySeries(pointCode, days, startDate, endDate));
    }

    /** 手动补算最近一小时/最近一天的环境统计数据 */
    @PostMapping("/aggregate")
    public Result<Map<String, Object>> aggregate() {
        return Result.ok(aggregationService.aggregateNow());
    }
}
