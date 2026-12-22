package com.paytrace;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paytrace.tx.TransactionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;


/** Runs the migrations and demo seed on real PostgreSQL. Used by `mvn verify`. */
@TestPropertySource(locations = "classpath:config/application.properties")
@SpringBootTest
class PostgresIT {

    @Autowired TransactionRepository transactions;

    @Test
    void migratesAndSeeds() {
        assertTrue(transactions.count() >= 60);
    }
}
