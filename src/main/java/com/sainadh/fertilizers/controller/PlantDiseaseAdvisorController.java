package com.sainadh.fertilizers.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * PlantDiseaseAdvisorController — Redirects legacy /disease-advisor path
 * to the unified /chatbot interface.
 */
@Controller
public class PlantDiseaseAdvisorController {

    @GetMapping("/disease-advisor")
    public String redirectLegacyAdvisor() {
        return "redirect:/chatbot";
    }
}
