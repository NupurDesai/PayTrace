package com.paytrace;

import static org.junit.jupiter.api.Assertions.*;

import com.paytrace.ops.ExceptionService;
import org.junit.jupiter.api.Test;

class WorkflowTest {
    @Test
    void approvalCannotBeSkipped() {
        assertTrue(ExceptionService.allowed("INVESTIGATING", "PENDING_APPROVAL"));
        assertFalse(ExceptionService.allowed("OPEN", "RESOLVED"));
        assertFalse(ExceptionService.allowed("CLOSED", "OPEN"));
    }
}
