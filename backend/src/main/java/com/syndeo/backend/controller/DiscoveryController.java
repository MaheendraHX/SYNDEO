package com.syndeo.backend.controller;

import com.syndeo.backend.dto.DiscoveryProfileResponse;
import com.syndeo.backend.dto.SkillRecommendationResponse;
import com.syndeo.backend.service.DiscoveryService;
import com.syndeo.backend.service.SkillRecommendationService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/discovery")
public class DiscoveryController {

    private final DiscoveryService discoveryService;
    private final SkillRecommendationService skillRecommendationService;

    public DiscoveryController(
            DiscoveryService discoveryService,
            SkillRecommendationService skillRecommendationService) {
        this.discoveryService = discoveryService;
        this.skillRecommendationService = skillRecommendationService;
    }

    @GetMapping
    public List<DiscoveryProfileResponse> searchProfiles(
            Authentication authentication,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String skill,
            @RequestParam(required = false) String interest) {
        long userId = ((Number) authentication.getPrincipal()).longValue();
        return discoveryService.searchProfiles(userId, search, skill, interest);
    }

    @GetMapping("/recommendations")
    public List<SkillRecommendationResponse> getSkillRecommendations(
            Authentication authentication) {
        long userId = ((Number) authentication.getPrincipal()).longValue();
        return skillRecommendationService.getRecommendations(userId);
    }
}
