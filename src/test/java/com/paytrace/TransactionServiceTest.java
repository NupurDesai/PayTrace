
package com.paytrace;

import static org.junit.jupiter.api.Assertions.*;

import com.paytrace.tx.*;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.server.ResponseStatusException;


@SpringBootTest
@TestPropertySource(locations = "classpath:config/application.properties")
class TransactionServiceTest {


    @Autowired
    TransactionService service;

    private Dtos.Create request(String amount) {
        return new Dtos.Create(
                "T-1", "M-1", "C-1",
                new BigDecimal(amount), "INR",
                Types.Method.UPI,
                Types.SourceStatus.SUCCESS,
                Types.SourceStatus.SUCCESS,
                Types.SourceStatus.FAILED);
    }

    @Test
    void idempotencyAndMismatch() {
        var first = service.create("test-key", request("10.00"));
        var second = service.create("test-key", request("10.00"));

        assertEquals(first.transaction().id(), second.transaction().id());
        assertEquals(Types.Status.INCONSISTENT, first.transaction().status());

        assertThrows(
                ResponseStatusException.class,
                () -> service.create("test-key", request("11.00")));
    }
}
