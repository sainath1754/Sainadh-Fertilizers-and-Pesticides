package com.sainadh.fertilizers.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.util.List;

/**
 * DiseaseAdvisoryResponse — DTO that maps the JSON response
 * from the Python AI service (/api/end-to-end).
 *
 * Success shape:
 * {
 *   "status"         : "success",
 *   "disease"        : "Early blight",
 *   "crop"           : "Tomato",
 *   "confidence"     : 0.947,
 *   "treatment"      : "Apply Bordeaux mixture...",
 *   "sources"        : ["ICAR/FAO Knowledge Base"],
 *   "top_predictions": [{"class": "Tomato___Early_blight", "confidence": 94.7}]
 * }
 *
 * Error shape:
 * {
 *   "status" : "error",
 *   "message": "..."
 * }
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class DiseaseAdvisoryResponse {

    private String status;
    private String disease;
    private String crop;
    private Double confidence;
    private String treatment;
    private List<String> sources;

    /** Populated when status = "error" */
    private String message;

    @JsonProperty("top_predictions")
    private List<TopPrediction> topPredictions;

    // ── Nested ────────────────────────────────────────────────────
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class TopPrediction {
        /** "class" is a Java keyword — mapped via @JsonProperty */
        @JsonProperty("class")
        private String className;

        private Double confidence;
    }

    // ── Convenience helpers ───────────────────────────────────────
    public boolean isSuccess() {
        return "success".equalsIgnoreCase(status);
    }

    /** Confidence as 0–100 percentage string (e.g. "94.7") */
    public String getConfidencePercent() {
        if (confidence == null) return "0.0";
        return String.format("%.1f", confidence * 100);
    }
}
