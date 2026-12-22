package com.emsi.backend;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AppTest {
    @BeforeEach
    void resetStore() {
        App.seedDefaults();
    }

    @Test
    void healthPayloadContainsUpStatus() {
        String payload = App.getHealthPayload();
        assertTrue(payload.contains("\"status\":\"UP\""));
        assertTrue(payload.contains("\"service\":\"backend\""));
    }

    @Test
    void infoPayloadContainsVersion2() {
        String payload = App.getInfoPayload();
        assertTrue(payload.contains("emsi-devops-backend"));
        assertTrue(payload.contains("2.0.0"));
    }

    @Test
    void crudTasksLifecycleWorks() {
        App.TaskItem created = App.addTask("Verify Compose", "infra-deploy-repo", "PENDING");
        assertEquals("PENDING", created.status);
        assertTrue(App.listTasksJson().contains("Verify Compose"));

        App.TaskItem cycled = App.cycleStatus(created.id);
        assertNotNull(cycled);
        assertEquals("IN_PROGRESS", cycled.status);

        assertTrue(App.deleteTask(created.id));
        assertFalse(App.listTasksJson().contains("Verify Compose"));
    }
}
