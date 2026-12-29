package com.aquasentinel.servicedetectionfuites;

import com.aquasentinel.servicedetectionfuites.controller.LeakDetectionController;
import com.aquasentinel.servicedetectionfuites.exception.GlobalExceptionHandler;
import com.aquasentinel.servicedetectionfuites.model.*;
import com.aquasentinel.servicedetectionfuites.repository.*;
import com.aquasentinel.servicedetectionfuites.service.LeakDetectionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Codes de retour de POST et PUT /api/leaks (sans MongoDB, sans RabbitMQ, sans sécurité). */
class LeakDetectionApiTests {

    private static final String UUID_MANUEL = "MANUEL-[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}";

    private final LeakDetectionRepository leakRepo = mock(LeakDetectionRepository.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        LeakDetectionService service = new LeakDetectionService(leakRepo, mock(DetectionRuleRepository.class),
                mock(LeakVerificationRepository.class), mock(LeakStatusHistoryRepository.class));
        mvc = MockMvcBuilders.standaloneSetup(new LeakDetectionController(service))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        when(leakRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(leakRepo.findById("f1")).thenAnswer(i -> Optional.of(LeakDetection.builder()
                .id("f1").buildingId(1L).measurementId("REL-1").method(DetectionMethod.NIGHT_FLOW)
                .measuredValue(1.0).expectedValue(1.0).status(DetectionStatus.NEW).build()));
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String json) throws Exception {
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private void expect400(MockHttpServletRequestBuilder request, String path, String json, String message) throws Exception {
        send(request, json)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value(containsString(message)))
                .andExpect(jsonPath("$.path").value(path));
        verify(leakRepo, never()).save(any());
    }

    private void expect400OnPostAndPut(String json, String message) throws Exception {
        expect400(post("/api/leaks"), "/api/leaks", json, message);
        expect400(put("/api/leaks/f1"), "/api/leaks/f1", json, message);
    }

    @Test
    void creationNormale_201() throws Exception {
        send(post("/api/leaks"), """
                {"buildingId":1,"measurementId":"REL-2","method":"NIGHT_FLOW","measuredValue":15,"expectedValue":10}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.measurementId").value("REL-2"))
                .andExpect(jsonPath("$.riskLevel").value("HIGH"));
    }

    @Test
    void sansMeasuredValue_400() throws Exception {
        expect400OnPostAndPut("{\"method\":\"NIGHT_FLOW\",\"expectedValue\":1}", "manquant(s) : measuredValue");
    }

    @Test
    void sansExpectedValue_400() throws Exception {
        expect400OnPostAndPut("{\"method\":\"NIGHT_FLOW\",\"measuredValue\":1}", "manquant(s) : expectedValue");
    }

    @Test
    void sansMethod_400() throws Exception {
        expect400OnPostAndPut("{\"measuredValue\":1,\"expectedValue\":1}", "manquant(s) : method");
    }

    @Test
    void plusieursChampsManquants_400() throws Exception {
        expect400OnPostAndPut("{}", "method, measuredValue, expectedValue");
    }

    @Test
    void methodInconnue_400() throws Exception {
        expect400OnPostAndPut("{\"method\":\"INCONNUE\",\"measuredValue\":1,\"expectedValue\":1}",
                "Valeur invalide pour method : INCONNUE. Valeurs possibles : NIGHT_FLOW");
    }

    @Test
    void texteALaPlaceDUnNombre_400() throws Exception {
        expect400OnPostAndPut("{\"method\":\"NIGHT_FLOW\",\"measuredValue\":\"abc\",\"expectedValue\":1}",
                "Valeur invalide pour measuredValue : abc");
    }

    @ParameterizedTest
    @ValueSource(strings = {"{oops", ""})
    void jsonInvalideOuAbsent_400(String json) throws Exception {
        expect400OnPostAndPut(json, "JSON invalide ou absent");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "\"measurementId\":null,", "\"measurementId\":\"  \","})
    void deuxCreationsSansMeasurementId_201(String measurementId) throws Exception {
        String json = "{" + measurementId + "\"method\":\"NIGHT_FLOW\",\"measuredValue\":1,\"expectedValue\":1}";
        send(post("/api/leaks"), json).andExpect(status().isCreated());
        send(post("/api/leaks"), json).andExpect(status().isCreated());

        ArgumentCaptor<LeakDetection> saved = ArgumentCaptor.forClass(LeakDetection.class);
        verify(leakRepo, times(2)).save(saved.capture());
        List<String> ids = saved.getAllValues().stream().map(LeakDetection::getMeasurementId).toList();
        assertThat(ids).doesNotHaveDuplicates().allMatch(id -> id.matches(UUID_MANUEL));
    }

    @Test
    void measurementIdDejaUtilise_409() throws Exception {
        when(leakRepo.existsByMeasurementId("REL-1")).thenReturn(true);
        send(post("/api/leaks"), """
                {"measurementId":"REL-1","method":"NIGHT_FLOW","measuredValue":1,"expectedValue":1}""")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Ce relevé a déjà été analysé : REL-1"));
        verify(leakRepo, never()).save(any());
    }

    @Test
    void doublonRefuseParMongo_409() throws Exception {
        doThrow(new DuplicateKeyException("E11000")).when(leakRepo).save(any());
        send(post("/api/leaks"), """
                {"measurementId":"REL-3","method":"NIGHT_FLOW","measuredValue":1,"expectedValue":1}""")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void modificationSansMeasurementId_gardeLAncien() throws Exception {
        send(put("/api/leaks/f1"), "{\"buildingId\":1,\"method\":\"SUDDEN_PEAK\",\"measuredValue\":30,\"expectedValue\":10}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.measurementId").value("REL-1"))
                .andExpect(jsonPath("$.method").value("SUDDEN_PEAK"))
                .andExpect(jsonPath("$.riskLevel").value("CRITICAL"));
    }
}
