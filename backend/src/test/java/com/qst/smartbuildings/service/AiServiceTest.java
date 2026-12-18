package com.qst.smartbuildings.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AiServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void detectPersistsAlertWhenViolationAndEquipmentProvided() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        AlertService alertService = mock(AlertService.class);
        byte[] response = ("[{\"type\":3,\"detection_name\":\"吸烟\",\"total_objects\":1,"
                + "\"valid_count\":1,\"boxes\":[]}]").getBytes(StandardCharsets.UTF_8);
        when(restTemplate.postForEntity(anyString(), any(HttpEntity.class), eq(byte[].class)))
                .thenReturn(new ResponseEntity<>(response, HttpStatus.OK));
        when(alertService.hasRecentAiAlert(eq(339), anyString())).thenReturn(false);
        when(alertService.insertAiAlert(eq(339), anyString(), anyString(), any())).thenReturn(true);

        AiService service = new AiService(restTemplate, alertService,
                "http://127.0.0.1:5000", tempDir.toString());
        MockMultipartFile file = new MockMultipartFile(
                "file", "test.png", "image/png", new byte[]{1, 2, 3});

        Object result = service.detect(file, List.of(3), 339);

        assertEquals(1, ((Number) ((Map<?, ?>) result).get("alertsCreated")).intValue());
        verify(alertService).insertAiAlert(eq(339), eq("工作现场抽烟"),
                contains("检测数量：1"), contains("/ai_image/ai-"));
    }

    @Test
    void detectDoesNotPersistWithoutEquipment() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        AlertService alertService = mock(AlertService.class);
        byte[] response = ("[{\"type\":3,\"detection_name\":\"吸烟\",\"total_objects\":1,"
                + "\"valid_count\":1,\"boxes\":[]}]").getBytes(StandardCharsets.UTF_8);
        when(restTemplate.postForEntity(anyString(), any(HttpEntity.class), eq(byte[].class)))
                .thenReturn(new ResponseEntity<>(response, HttpStatus.OK));

        AiService service = new AiService(restTemplate, alertService,
                "http://127.0.0.1:5000", tempDir.toString());
        MockMultipartFile file = new MockMultipartFile(
                "file", "test.png", "image/png", new byte[]{1, 2, 3});

        Object result = service.detect(file, List.of(3), null);

        assertEquals(0, ((Number) ((Map<?, ?>) result).get("alertsCreated")).intValue());
        verifyNoInteractions(alertService);
    }
}
