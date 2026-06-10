package com.studylock.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.studylock.model.Question;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.Map;
import java.util.UUID;

/**
 * Calls the Anthropic Claude API to generate subject-specific study questions.
 *
 * Generated questions are cached in Redis so the same subject/difficulty
 * combo doesn't re-call the API within the cache TTL window.
 *
 * Interview talking point: using WebClient (non-blocking) instead of
 * RestTemplate so question generation doesn't tie up a thread while
 * waiting for the Claude API response.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ClaudeService {

    private final WebClient.Builder webClientBuilder;
    private final ObjectMapper objectMapper;

    @Value("${claude.api.key}")
    private String claudeApiKey;

    @Value("${claude.api.url:https://api.anthropic.com/v1/messages}")
    private String claudeApiUrl;

    @Value("${claude.model:claude-sonnet-4-20250514}")
    private String claudeModel;

    /**
     * Generate a study question for the given subject and difficulty.
     * Cached in Redis — same subject+difficulty combo returns cached question.
     */
    @Cacheable(value = "questions", key = "#subject + ':' + #difficulty")
    public Question generateQuestion(String sessionId, String subject, String difficulty) {
        log.info("Generating question for subject={} difficulty={}", subject, difficulty);

        String prompt = buildPrompt(subject, difficulty);

        String responseText = webClientBuilder.build()
                .post()
                .uri(claudeApiUrl)
                .header("x-api-key", claudeApiKey)
                .header("anthropic-version", "2023-06-01")
                .header("Content-Type", "application/json")
                .bodyValue(Map.of(
                        "model", claudeModel,
                        "max_tokens", 512,
                        "messages", new Object[]{
                                Map.of("role", "user", "content", prompt)
                        }
                ))
                .retrieve()
                .bodyToMono(String.class)
                .block();

        return parseResponse(responseText, sessionId, subject, difficulty);
    }

    /**
     * Validate a user's answer against the correct answer.
     * Uses Claude to evaluate free-text answers so partial credit / paraphrasing works.
     */
    public boolean validateAnswer(String question, String correctAnswer, String userAnswer) {
        String prompt = String.format(
                "Question: %s\nCorrect answer: %s\nStudent answer: %s\n\n" +
                "Is the student's answer correct or close enough to be correct? " +
                "Respond with only 'true' or 'false'.",
                question, correctAnswer, userAnswer
        );

        String response = webClientBuilder.build()
                .post()
                .uri(claudeApiUrl)
                .header("x-api-key", claudeApiKey)
                .header("anthropic-version", "2023-06-01")
                .header("Content-Type", "application/json")
                .bodyValue(Map.of(
                        "model", claudeModel,
                        "max_tokens", 10,
                        "messages", new Object[]{
                                Map.of("role", "user", "content", prompt)
                        }
                ))
                .retrieve()
                .bodyToMono(String.class)
                .block();

        try {
            JsonNode root = objectMapper.readTree(response);
            String text = root.path("content").get(0).path("text").asText().trim().toLowerCase();
            return text.contains("true");
        } catch (Exception e) {
            log.error("Error parsing validation response", e);
            return false;
        }
    }

    private String buildPrompt(String subject, String difficulty) {
        return String.format(
                "Generate a single %s-difficulty study question for the subject: %s.\n\n" +
                "Respond in this exact JSON format:\n" +
                "{\n" +
                "  \"question\": \"...\",\n" +
                "  \"answer\": \"...\",\n" +
                "  \"explanation\": \"...\"\n" +
                "}",
                difficulty, subject
        );
    }

    private Question parseResponse(String responseJson, String sessionId, String subject, String difficulty) {
        try {
            JsonNode root = objectMapper.readTree(responseJson);
            String content = root.path("content").get(0).path("text").asText();
            // Strip markdown code fences if present
            content = content.replaceAll("```json|```", "").trim();
            JsonNode parsed = objectMapper.readTree(content);

            return Question.builder()
                    .questionId(UUID.randomUUID().toString())
                    .sessionId(sessionId)
                    .subject(subject)
                    .difficulty(difficulty)
                    .text(parsed.path("question").asText())
                    .correctAnswer(parsed.path("answer").asText())
                    .explanation(parsed.path("explanation").asText())
                    .build();
        } catch (Exception e) {
            log.error("Failed to parse Claude response: {}", responseJson, e);
            throw new RuntimeException("Failed to parse Claude API response", e);
        }
    }
}
