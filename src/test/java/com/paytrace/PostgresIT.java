package com.paytrace;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paytrace.tx.TransactionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Runs the migrations and demo seed on real PostgreSQL. Used by `mvn verify`. */
@Testcontainers
@SpringBootTest
class PostgresIT {
    @Container @ServiceConnection
    static PostgreSQLContainer<?> db = new PostgreSQLContainer<>("postgres:17");

    @Autowired TransactionRepository transactions;

    @Test
    void migratesAndSeeds() {
        assertTrue(transactions.count() >= 60);
    }
}
