package com.qst.smartbuildings.controller;

import com.qst.smartbuildings.entity.Result;
import com.qst.smartbuildings.service.AiService;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/ai")
public class AiController {

    private final AiService aiService;

    public AiController(AiService aiService) {
        this.aiService = aiService;
    }

    @PostMapping("/detect")
    public Result<Object> detect(@RequestParam("file") MultipartFile file,
                                 @RequestParam(value = "type", required = false) List<Integer> types,
                                 @RequestParam(value = "equipmentId", required = false) Integer equipmentId) {
        return Result.ok(aiService.detect(file, types, equipmentId));
    }

    @PostMapping("/craneSafety")
    public Result<Object> craneSafety(@RequestBody Map<String, Object> body) {
        return Result.ok(aiService.craneSafety(body));
    }

    @PostMapping("/health")
    public Result<Object> health() {
        return Result.ok(aiService.health());
    }
}
