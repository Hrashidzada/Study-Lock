package com.studylock.service;

import com.google.cloud.firestore.Firestore;
import com.studylock.model.Question;
import com.studylock.model.StudySession;
import com.studylock.model.StudySession.SessionStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;

/**
 * Manages the lifecycle of study sessions.
 *
 * Storage strategy:
 * - Firebase Firestore: persistent storage for all sessions and results
 * - Redis: active session cache + question cache for sub-millisecond retrieval
 *
 * When a session starts, it's written to both Firebase and Redis.
 * Question fetches during an active session hit Redis only.
 * On session end, final stats are written to Firebase and Redis entry is evicted.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SessionService {

    private final Firestore firestore;
    private final ClaudeService claudeService;
    private final RedisTemplate<String, Object> redisTemplate;

    private static final String SESSIONS_COLLECTION = "sessions";
    private static final String SESSION_CACHE_PREFIX = "session:";
    private static final String QUESTION_CACHE_PREFIX = "question:";

    /**
     * Start a new study session. Writes to Firebase and caches in Redis.
     */
    public StudySession startSession(String userId, String subject,
                                     String difficulty, List<String> blockedApps) {
        String sessionId = UUID.randomUUID().toString();

        StudySession session = StudySession.builder()
                .sessionId(sessionId)
                .userId(userId)
                .subject(subject)
                .difficulty(difficulty)
                .blockedApps(blockedApps)
                .status(SessionStatus.ACTIVE)
                .questionsAnswered(0)
                .questionsCorrect(0)
                .startedAt(Instant.now())
                .build();

        // Persist to Firebase Firestore (NoSQL)
        persistToFirebase(session);

        // Cache active session in Redis for fast retrieval during unlock attempts
        String cacheKey = SESSION_CACHE_PREFIX + sessionId;
        redisTemplate.opsForValue().set(cacheKey, session);

        log.info("Started session {} for user {} subject '{}'", sessionId, userId, subject);
        return session;
    }

    /**
     * Get the next question for an active session.
     * Returns from Redis cache if available; generates via Claude API if not.
     */
    public Question getNextQuestion(String sessionId) {
        // Check Redis for cached question first
        String qCacheKey = QUESTION_CACHE_PREFIX + sessionId;
        Question cached = (Question) redisTemplate.opsForValue().get(qCacheKey);
        if (cached != null) {
            log.debug("Cache hit: returning cached question for session {}", sessionId);
            return cached;
        }

        // Get session from Redis cache
        StudySession session = getActiveSession(sessionId);
        if (session == null) {
            throw new RuntimeException("No active session found: " + sessionId);
        }

        // Generate new question via Claude API
        Question question = claudeService.generateQuestion(
                sessionId, session.getSubject(), session.getDifficulty()
        );

        // Cache the question in Redis
        redisTemplate.opsForValue().set(qCacheKey, question);

        return question;
    }

    /**
     * Submit an answer. Validates via Claude, updates session stats, unlocks apps if correct.
     */
    public AnswerResult submitAnswer(String sessionId, String questionId,
                                     String userAnswer) {
        StudySession session = getActiveSession(sessionId);
        if (session == null) {
            throw new RuntimeException("No active session: " + sessionId);
        }

        // Get the current question
        String qCacheKey = QUESTION_CACHE_PREFIX + sessionId;
        Question question = (Question) redisTemplate.opsForValue().get(qCacheKey);
        if (question == null) {
            throw new RuntimeException("Question not found for session: " + sessionId);
        }

        boolean correct = claudeService.validateAnswer(
                question.getText(), question.getCorrectAnswer(), userAnswer
        );

        // Update session stats
        session.setQuestionsAnswered(session.getQuestionsAnswered() + 1);
        if (correct) {
            session.setQuestionsCorrect(session.getQuestionsCorrect() + 1);
            // Evict question cache — next call will generate a new question
            redisTemplate.delete(qCacheKey);
        }

        // Update Redis cache
        redisTemplate.opsForValue().set(SESSION_CACHE_PREFIX + sessionId, session);

        // Persist updated stats to Firebase
        persistToFirebase(session);

        log.info("Session {} answer {}: correct={}", sessionId, questionId, correct);
        return new AnswerResult(correct, question.getExplanation(), correct ? session.getBlockedApps() : List.of());
    }

    /**
     * End a session (user manually stops or time limit reached).
     */
    public StudySession endSession(String sessionId) {
        StudySession session = getActiveSession(sessionId);
        if (session == null) {
            throw new RuntimeException("No active session: " + sessionId);
        }

        session.setStatus(SessionStatus.COMPLETED);
        session.setEndedAt(Instant.now());

        // Final write to Firebase
        persistToFirebase(session);

        // Evict from Redis
        redisTemplate.delete(SESSION_CACHE_PREFIX + sessionId);
        redisTemplate.delete(QUESTION_CACHE_PREFIX + sessionId);

        log.info("Ended session {} — {}/{} correct",
                sessionId, session.getQuestionsCorrect(), session.getQuestionsAnswered());
        return session;
    }

    private StudySession getActiveSession(String sessionId) {
        return (StudySession) redisTemplate.opsForValue().get(SESSION_CACHE_PREFIX + sessionId);
    }

    private void persistToFirebase(StudySession session) {
        try {
            firestore.collection(SESSIONS_COLLECTION)
                    .document(session.getSessionId())
                    .set(session)
                    .get(); // blocking write for consistency
        } catch (InterruptedException | ExecutionException e) {
            log.error("Firebase write failed for session {}", session.getSessionId(), e);
            Thread.currentThread().interrupt();
        }
    }

    public record AnswerResult(boolean correct, String explanation, List<String> unlockedApps) {}
}
