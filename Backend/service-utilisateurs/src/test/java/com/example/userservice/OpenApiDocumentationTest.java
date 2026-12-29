package com.example.userservice;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Vérifie que la documentation OpenAPI (lue par la Gateway) décrit codes de retour et sécurité. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OpenApiDocumentationTest {

    @Autowired MockMvc mvc;

    @Test
    void apiDocsDescribeStatusCodesAndBearerSecurity() throws Exception {
        mvc.perform(get("/v3/api-docs").header("X-Gateway-Secret", "aquasentinel-gateway-2026"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                .andExpect(jsonPath("$.paths['/api/users'].post.responses['201']").exists())
                .andExpect(jsonPath("$.paths['/api/users'].post.responses['409']").exists())
                .andExpect(jsonPath("$.paths['/api/users/{id}'].delete.responses['204']").exists())
                .andExpect(jsonPath("$.paths['/api/users/{id}'].get.responses['401']").exists())
                .andExpect(jsonPath("$.paths['/api/users/{id}'].get.responses['403']").exists())
                .andExpect(jsonPath("$.paths['/api/users/{id}/workload'].get.responses['503']").exists());
    }
}
