package com.syndeo.backend.dto;

import java.math.BigDecimal;
import java.util.List;

public record SkillRecommendationResponse(
        long id,
        String name,
        String bio,
        String experience,
        String goal,
        List<String> sharedSkills,
        BigDecimal score,
        String explanation
) {
}
