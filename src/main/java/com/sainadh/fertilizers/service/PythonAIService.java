package com.sainadh.fertilizers.service;

import com.sainadh.fertilizers.model.DiseaseAdvisoryResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * PythonAIService — HTTP client that calls the Flask AI microservice.
 *
 * Endpoint: POST http://localhost:5000/api/end-to-end
 * Payload : { "image_base64": "...", "user_id": 123 }
 * Response: DiseaseAdvisoryResponse
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PythonAIService {

    private final RestTemplate restTemplate;

    @Value("${python.ai.service.url:http://localhost:5000}")
    private String pythonServiceUrl;

    /**
     * Calls the Python end-to-end pipeline.
     *
     * @param imageBase64  Base64-encoded image string (may include data: prefix)
     * @param userId       ID of the authenticated user (for logging on Python side)
     * @return             DiseaseAdvisoryResponse with status, disease, treatment, etc.
     */
    public DiseaseAdvisoryResponse endToEndDiagnose(String imageBase64, Long userId) {
        String url = pythonServiceUrl + "/api/end-to-end";

        // ── Build request body ────────────────────────────────────
        Map<String, Object> body = new HashMap<>();
        body.put("image_base64", imageBase64);
        body.put("user_id", userId != null ? userId : "anonymous");

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setAccept(List.of(MediaType.APPLICATION_JSON));

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);

        try {
            log.info("[PythonAIService] POST {} | user_id={}", url, userId);

            ResponseEntity<DiseaseAdvisoryResponse> response =
                    restTemplate.exchange(url, HttpMethod.POST, entity,
                                          DiseaseAdvisoryResponse.class);

            DiseaseAdvisoryResponse result = response.getBody();
            if (result != null) {
                log.info("[PythonAIService] disease={} confidence={}%",
                        result.getDisease(), result.getConfidencePercent());
            }
            return result;

        } catch (ResourceAccessException ex) {
            // Python service is not running or unreachable
            log.warn("[PythonAIService] Service unreachable at {} — {}", url, ex.getMessage());
            return buildError(
                "The AI diagnostic service is currently offline. " +
                "Please ensure the Python service is running on port 5000 and try again."
            );

        } catch (Exception ex) {
            log.error("[PythonAIService] Unexpected error: {}", ex.getMessage(), ex);
            return buildError("An unexpected error occurred: " + ex.getMessage());
        }
    }

    /**
     * Calls the Python RAG conversational chat endpoint (/chat).
     *
     * @param message  Farmer question
     * @param crop     Optional diagnosed crop context
     * @param disease  Optional diagnosed disease context
     * @return         Response map with status, reply, and sources
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> chat(String message, String crop, String disease) {
        String url = pythonServiceUrl + "/chat";

        Map<String, Object> body = new HashMap<>();
        body.put("message", message);
        if (crop != null && !crop.isBlank()) body.put("crop", crop);
        if (disease != null && !disease.isBlank()) body.put("disease", disease);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setAccept(List.of(MediaType.APPLICATION_JSON));

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);

        try {
            log.info("[PythonAIService] POST {} | message_len={}", url, message.length());
            ResponseEntity<Map> response = restTemplate.exchange(url, HttpMethod.POST, entity, Map.class);
            return response.getBody() != null
                    ? response.getBody()
                    : Map.of("status", "error", "message", "Empty response from AI chat service.");
        } catch (ResourceAccessException ex) {
            log.warn("[PythonAIService] Chat service unreachable at {} — {}", url, ex.getMessage());
            return Map.of("status", "error", "message", "AI chat service is currently offline.");
        } catch (Exception ex) {
            log.error("[PythonAIService] Chat error: {}", ex.getMessage(), ex);
            return Map.of("status", "error", "message", ex.getMessage());
        }
    }

    // ── Private helpers ───────────────────────────────────────────

    private DiseaseAdvisoryResponse buildError(String message) {
        DiseaseAdvisoryResponse err = new DiseaseAdvisoryResponse();
        err.setStatus("error");
        err.setMessage(message);
        return err;
    }
}
