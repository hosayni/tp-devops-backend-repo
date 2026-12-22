package com.emsi.backend;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppTest {
    @Test
    void healthPayloadContainsUpStatus() {
        String payload = App.getHealthPayload();
        assertTrue(payload.contains("\"status\":\"UP\""));
        assertTrue(payload.contains("\"service\":\"backend\""));
    }

    @Test
    void infoPayloadContainsAppName() {
        String payload = App.getInfoPayload();
        assertTrue(payload.contains("emsi-devops-backend"));
    }
}
