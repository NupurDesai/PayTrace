
package com.paytrace;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;



@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(locations = "classpath:config/application.properties")
class SecurityTest {


    @Autowired
    MockMvc mvc;

    @Test
    void apiNeedsLogin() throws Exception {
        mvc.perform(get("/api/transactions"))
                .andExpect(status().isUnauthorized());

        mvc.perform(post("/api/auth/login")
                .contentType("application/json")
                .content("{\"username\":\"viewer\",\"password\":\"paytrace-demo\"}"))
                .andExpect(status().isOk());
    }
}
