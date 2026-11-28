package com.syndeo.backend.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.syndeo.backend.dto.SkillRecommendationResponse;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class SkillRecommendationService {

    private static final String ALGORITHM_VERSION = "skill-overlap-v1";
    private static final int RECOMMENDATION_LIMIT = 10;

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public SkillRecommendationService(
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public List<SkillRecommendationResponse> getRecommendations(long requesterId) {
        if (requesterId <= 0) {
            throw new IllegalArgumentException("User ID must be a positive number.");
        }

        Integer requesterSkillCount = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM user_skills
                WHERE user_id = ?
                """,
                Integer.class,
                requesterId);

        if (requesterSkillCount == null || requesterSkillCount == 0) {
            return List.of();
        }

        List<Map<String, Object>> candidates = jdbcTemplate.queryForList("""
                SELECT p.user_id,
                       p.display_name,
                       p.bio,
                       p.experience_level,
                       p.goals,
                       COUNT(DISTINCT candidate_skill.skill_id) AS candidate_skill_count,
                       COUNT(DISTINCT requester_skill.skill_id) AS shared_skill_count
                FROM profiles p
                JOIN users u ON u.id = p.user_id
                JOIN user_skills candidate_skill
                     ON candidate_skill.user_id = p.user_id
                LEFT JOIN user_skills requester_skill
                       ON requester_skill.skill_id = candidate_skill.skill_id
                      AND requester_skill.user_id = ?
                WHERE u.is_active = TRUE
                  AND p.user_id <> ?
                GROUP BY p.user_id, p.display_name, p.bio,
                         p.experience_level, p.goals
                HAVING COUNT(DISTINCT requester_skill.skill_id) > 0
                ORDER BY
                    (COUNT(DISTINCT requester_skill.skill_id) * 1.0 /
                        (? + COUNT(DISTINCT candidate_skill.skill_id) -
                         COUNT(DISTINCT requester_skill.skill_id))) DESC,
                    COUNT(DISTINCT requester_skill.skill_id) DESC,
                    p.display_name,
                    p.user_id
                LIMIT ?
                """,
                requesterId,
                requesterId,
                requesterSkillCount,
                RECOMMENDATION_LIMIT);

        List<SkillRecommendationResponse> recommendations = new ArrayList<>();

        for (Map<String, Object> candidate : candidates) {
            long candidateId = number(candidate, "user_id").longValue();
            int candidateSkillCount = number(
                    candidate, "candidate_skill_count").intValue();
            int sharedSkillCount = number(
                    candidate, "shared_skill_count").intValue();
            List<String> sharedSkills = jdbcTemplate.queryForList("""
                    SELECT s.name
                    FROM user_skills matched_skill
                    JOIN skills s ON s.id = matched_skill.skill_id
                    JOIN user_skills requester_skill
                         ON requester_skill.skill_id = matched_skill.skill_id
                        AND requester_skill.user_id = ?
                    WHERE matched_skill.user_id = ?
                    ORDER BY s.name
                    """,
                    String.class,
                    requesterId,
                    candidateId);
            BigDecimal score = calculateScore(
                    requesterSkillCount,
                    candidateSkillCount,
                    sharedSkillCount);
            String explanation = explanation(sharedSkills);

            SkillRecommendationResponse recommendation =
                    new SkillRecommendationResponse(
                            candidateId,
                            (String) candidate.get("display_name"),
                            (String) candidate.get("bio"),
                            (String) candidate.get("experience_level"),
                            (String) candidate.get("goals"),
                            sharedSkills,
                            score,
                            explanation);

            jdbcTemplate.update("""
                    INSERT INTO recommendation_logs
                        (requester_user_id, candidate_user_id, score,
                         explanation, algorithm_version)
                    VALUES (?, ?, ?, ?, ?)
                    """,
                    requesterId,
                    candidateId,
                    score,
                    explanation,
                    ALGORITHM_VERSION);

            recommendations.add(recommendation);
        }

        return List.copyOf(recommendations);
    }

    private BigDecimal calculateScore(
            int requesterSkillCount,
            int candidateSkillCount,
            int sharedSkillCount) {
        int unionSkillCount =
                requesterSkillCount + candidateSkillCount - sharedSkillCount;

        return BigDecimal.valueOf(sharedSkillCount)
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(unionSkillCount), 3, RoundingMode.HALF_UP);
    }

    private String explanation(List<String> sharedSkills) {
        try {
            return objectMapper.writeValueAsString(Map.of(
                    "algorithmVersion", ALGORITHM_VERSION,
                    "sharedSkills", sharedSkills));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException(
                    "Could not serialize recommendation explanation.",
                    exception);
        }
    }

    private Number number(Map<String, Object> row, String column) {
        Object value = row.get(column);
        if (value instanceof Number number) {
            return number;
        }
        throw new IllegalStateException(
                "Recommendation query returned an invalid " + column + ".");
    }
}
