package com.syndeo.backend.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.syndeo.backend.dto.SkillRecommendationResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.h2.jdbcx.JdbcDataSource;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class SkillRecommendationServiceTest {

    private JdbcTemplate jdbcTemplate;
    private SkillRecommendationService service;

    @BeforeEach
    void setUp() {
        jdbcTemplate = mock(JdbcTemplate.class);
        service = new SkillRecommendationService(
                jdbcTemplate,
                new ObjectMapper());
    }

    @Test
    void invalidRequesterIdIsRejectedWithoutDatabaseAccess() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.getRecommendations(0));

        verifyNoMoreInteractions(jdbcTemplate);
    }

    @Test
    void requesterWithoutSkillsGetsNoRecommendations() {
        when(jdbcTemplate.queryForObject(
                anyString(), eq(Integer.class), eq(7L)))
                .thenReturn(0);

        assertEquals(List.of(), service.getRecommendations(7));

        verify(jdbcTemplate).queryForObject(
                anyString(), eq(Integer.class), eq(7L));
        verifyNoMoreInteractions(jdbcTemplate);
    }

    @Test
    void recommendationsIncludeJaccardScoreAndAreLogged() throws Exception {
        when(jdbcTemplate.queryForObject(
                anyString(), eq(Integer.class), eq(7L)))
                .thenReturn(3);
        when(jdbcTemplate.queryForList(
                anyString(), any(Object[].class)))
                .thenReturn(List.of(Map.of(
                        "user_id", 11L,
                        "display_name", "Sam",
                        "bio", "Builds web apps",
                        "experience_level", "Intermediate",
                        "goals", "Find a collaborator",
                        "candidate_skill_count", 3L,
                        "shared_skill_count", 2L)));
        when(jdbcTemplate.queryForList(
                anyString(), eq(String.class), any(Object[].class)))
                .thenReturn(List.of("Java", "SQL"));

        List<SkillRecommendationResponse> results =
                service.getRecommendations(7);

        assertEquals(1, results.size());
        assertEquals(11, results.get(0).id());
        assertEquals(List.of("Java", "SQL"), results.get(0).sharedSkills());
        assertEquals("50.000", results.get(0).score().toPlainString());
        var explanation = new ObjectMapper().readTree(
                results.get(0).explanation());
        assertEquals(
                "skill-overlap-v1",
                explanation.path("algorithmVersion").asText());
        assertEquals(2, explanation.path("sharedSkills").size());
        assertEquals(
                "Java",
                explanation.path("sharedSkills").get(0).asText());
        assertEquals(
                "SQL",
                explanation.path("sharedSkills").get(1).asText());
        verify(jdbcTemplate).update(
                anyString(),
                eq(7L),
                eq(11L),
                eq(results.get(0).score()),
                eq(results.get(0).explanation()),
                eq("skill-overlap-v1"));
    }

    @Test
    void recommendationQueryRanksOnlyActiveProfilesWithSharedSkills() {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:recommendations;MODE=MySQL;DB_CLOSE_DELAY=-1");
        JdbcTemplate database = new JdbcTemplate(dataSource);
        createRecommendationSchema(database);
        addRecommendationFixtures(database);

        SkillRecommendationService databaseService =
                new SkillRecommendationService(database, new ObjectMapper());

        List<SkillRecommendationResponse> results =
                databaseService.getRecommendations(1);

        assertEquals(List.of(2L, 3L), results.stream()
                .map(SkillRecommendationResponse::id)
                .toList());
        assertEquals("50.000", results.get(0).score().toPlainString());
        assertEquals("33.333", results.get(1).score().toPlainString());
        assertEquals(
                2,
                database.queryForObject(
                        "SELECT COUNT(*) FROM recommendation_logs",
                        Integer.class));
    }

    private void createRecommendationSchema(JdbcTemplate database) {
        database.execute("""
                CREATE TABLE users (
                    id BIGINT PRIMARY KEY,
                    is_active BOOLEAN NOT NULL
                )
                """);
        database.execute("""
                CREATE TABLE profiles (
                    user_id BIGINT PRIMARY KEY,
                    display_name VARCHAR(120) NOT NULL,
                    bio VARCHAR(1000),
                    experience_level VARCHAR(40),
                    goals VARCHAR(1000)
                )
                """);
        database.execute("""
                CREATE TABLE skills (
                    id BIGINT PRIMARY KEY,
                    name VARCHAR(100) NOT NULL
                )
                """);
        database.execute("""
                CREATE TABLE user_skills (
                    user_id BIGINT NOT NULL,
                    skill_id BIGINT NOT NULL,
                    PRIMARY KEY (user_id, skill_id)
                )
                """);
        database.execute("""
                CREATE TABLE recommendation_logs (
                    id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
                    requester_user_id BIGINT NOT NULL,
                    candidate_user_id BIGINT NOT NULL,
                    score DECIMAL(6, 3) NOT NULL,
                    explanation VARCHAR(2000) NOT NULL,
                    algorithm_version VARCHAR(40) NOT NULL
                )
                """);
    }

    private void addRecommendationFixtures(JdbcTemplate database) {
        database.update("INSERT INTO users (id, is_active) VALUES (1, TRUE)");
        database.update("INSERT INTO users (id, is_active) VALUES (2, TRUE)");
        database.update("INSERT INTO users (id, is_active) VALUES (3, TRUE)");
        database.update("INSERT INTO users (id, is_active) VALUES (4, FALSE)");
        database.update("INSERT INTO users (id, is_active) VALUES (5, TRUE)");

        for (int userId = 1; userId <= 5; userId++) {
            database.update("""
                    INSERT INTO profiles
                        (user_id, display_name, bio, experience_level, goals)
                    VALUES (?, ?, NULL, NULL, NULL)
                    """,
                    userId,
                    "User " + userId);
        }

        database.update("INSERT INTO skills (id, name) VALUES (1, 'Java')");
        database.update("INSERT INTO skills (id, name) VALUES (2, 'SQL')");
        database.update("INSERT INTO skills (id, name) VALUES (3, 'Python')");
        database.update("INSERT INTO skills (id, name) VALUES (4, 'Scala')");
        database.update("INSERT INTO skills (id, name) VALUES (5, 'Rust')");

        addSkills(database, 1, 1, 2, 3);
        addSkills(database, 2, 1, 2, 4);
        addSkills(database, 3, 1);
        addSkills(database, 4, 1, 2, 3);
        addSkills(database, 5, 5);
    }

    private void addSkills(
            JdbcTemplate database,
            int userId,
            int... skillIds) {
        for (int skillId : skillIds) {
            database.update(
                    "INSERT INTO user_skills (user_id, skill_id) VALUES (?, ?)",
                    userId,
                    skillId);
        }
    }
}
