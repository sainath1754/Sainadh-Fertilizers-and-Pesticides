package com.sainadh.fertilizers.controller;

import com.sainadh.fertilizers.model.DiseaseAdvisoryResponse;
import com.sainadh.fertilizers.repository.UserRepository;
import com.sainadh.fertilizers.service.PythonAIService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * ChatbotController — Unified AI Agricultural Assistant & Plant Disease Advisor.
 * Combines foliar leaf scan (ViT-B/16 + RAG) with agronomic conversational AI.
 */
@Slf4j
@Controller
@RequiredArgsConstructor
public class ChatbotController {

    private final PythonAIService pythonAIService;
    private final UserRepository userRepository;

    // Show merged Chatbot & Disease Advisor page
    @GetMapping("/chatbot")
    public String chatbotPage() {
        return "chatbot";
    }

    // Leaf diagnosis API invoked from the unified Chatbot interface
    @PostMapping("/chatbot/api/diagnose")
    @ResponseBody
    public ResponseEntity<DiseaseAdvisoryResponse> diagnose(
            @RequestBody Map<String, String> requestBody,
            @AuthenticationPrincipal UserDetails userDetails) {

        String imageBase64 = requestBody.get("image_base64");

        if (imageBase64 == null || imageBase64.isBlank()) {
            return ResponseEntity.badRequest()
                    .body(buildError("No image provided. Please capture or upload a leaf photo."));
        }

        Long userId = null;
        if (userDetails != null) {
            userId = userRepository.findByUsername(userDetails.getUsername())
                    .map(u -> u.getId())
                    .orElse(null);
        }

        log.info("[Chatbot-Advisor] Running foliar diagnosis for user: {}",
                userDetails != null ? userDetails.getUsername() : "anonymous");

        DiseaseAdvisoryResponse response = pythonAIService.endToEndDiagnose(imageBase64, userId);

        if (response == null) {
            return ResponseEntity.internalServerError()
                    .body(buildError("AI Diagnostic Service is temporarily unreachable."));
        }

        return ResponseEntity.ok(response);
    }

    // Conversational RAG chat API invoked from the unified Chatbot interface
    @PostMapping("/chatbot/api/chat")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> chat(
            @RequestBody Map<String, String> requestBody) {

        String message = requestBody.get("message");
        if (message == null || message.isBlank()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("status", "error", "message", "Message cannot be empty."));
        }

        String crop = requestBody.getOrDefault("crop", "");
        String disease = requestBody.getOrDefault("disease", "");

        Map<String, Object> result = pythonAIService.chat(message, crop, disease);
        if ("error".equals(result.get("status"))) {
            return ResponseEntity.status(503).body(result);
        }
        return ResponseEntity.ok(result);
    }

    private DiseaseAdvisoryResponse buildError(String message) {
        DiseaseAdvisoryResponse err = new DiseaseAdvisoryResponse();
        err.setStatus("error");
        err.setMessage(message);
        return err;
    }
}
