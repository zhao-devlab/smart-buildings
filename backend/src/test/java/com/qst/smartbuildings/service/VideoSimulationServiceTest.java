package com.qst.smartbuildings.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VideoSimulationServiceTest {

    @Test
    void acceptsSafeStreamKeys() {
        assertTrue(VideoSimulationService.validStreamKey("test1"));
        assertTrue(VideoSimulationService.validStreamKey("live_01-a"));
    }

    @Test
    void rejectsUnsafeOrEmptyStreamKeys() {
        assertFalse(VideoSimulationService.validStreamKey(null));
        assertFalse(VideoSimulationService.validStreamKey(""));
        assertFalse(VideoSimulationService.validStreamKey("../test1"));
        assertFalse(VideoSimulationService.validStreamKey("live/01"));
        assertFalse(VideoSimulationService.validStreamKey("a".repeat(65)));
    }
}
