package com.studylock;

import com.google.cloud.firestore.CollectionReference;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.Firestore;
import com.studylock.model.Question;
import com.studylock.model.StudySession;
import com.studylock.service.ClaudeService;
import com.studylock.service.SessionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SessionServiceTest {

    @Mock private Firestore firestore;
    @Mock private ClaudeService claudeService;
    @Mock private RedisTemplate<String, Object> redisTemplate;
    @Mock private ValueOperations<String, Object> valueOps;
    @Mock private CollectionReference collectionRef;
    @Mock private DocumentReference docRef;

    @InjectMocks
    private SessionService sessionService;

    @BeforeEach
    void setUp() throws Exception {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(firestore.collection(anyString())).thenReturn(collectionRef);
        when(collectionRef.document(anyString())).thenReturn(docRef);
        when(docRef.set(any())).thenReturn(mock(com.google.api.core.ApiFuture.class));
    }

    @Test
    void startSession_shouldCreateSessionAndCacheIt() {
        StudySession session = sessionService.startSession(
                "user-123", "EECS 281", "medium", List.of("com.instagram.ios")
        );

        assertNotNull(session.getSessionId());
        assertEquals(StudySession.SessionStatus.ACTIVE, session.getStatus());
        assertEquals("EECS 281", session.getSubject());
        verify(valueOps).set(contains("session:"), any(StudySession.class));
    }

    @Test
    void getNextQuestion_shouldReturnCachedQuestionOnHit() {
        Question cached = Question.builder()
                .questionId("q-1")
                .sessionId("s-1")
                .text("What is the time complexity of a hash table lookup?")
                .correctAnswer("O(1) average case")
                .build();

        when(valueOps.get(contains("question:"))).thenReturn(cached);

        Question result = sessionService.getNextQuestion("s-1");

        assertEquals("q-1", result.getQuestionId());
        verifyNoInteractions(claudeService);
    }

    @Test
    void getNextQuestion_shouldCallClaudeOnCacheMiss() {
        StudySession session = StudySession.builder()
                .sessionId("s-1")
                .subject("EECS 281")
                .difficulty("medium")
                .status(StudySession.SessionStatus.ACTIVE)
                .build();

        Question generated = Question.builder()
                .questionId("q-2")
                .text("Explain Dijkstra's algorithm.")
                .correctAnswer("Single-source shortest path using a min-heap.")
                .build();

        when(valueOps.get(contains("question:"))).thenReturn(null);
        when(valueOps.get(contains("session:"))).thenReturn(session);
        when(claudeService.generateQuestion(any(), eq("EECS 281"), eq("medium")))
                .thenReturn(generated);

        Question result = sessionService.getNextQuestion("s-1");

        assertEquals("q-2", result.getQuestionId());
        verify(claudeService).generateQuestion("s-1", "EECS 281", "medium");
        verify(valueOps).set(contains("question:"), any(Question.class));
    }

    @Test
    void submitAnswer_shouldUnlockAppsOnCorrectAnswer() {
        StudySession session = StudySession.builder()
                .sessionId("s-1")
                .userId("user-1")
                .subject("EECS 281")
                .difficulty("medium")
                .blockedApps(List.of("com.instagram.ios", "com.tiktok.TikTok"))
                .questionsAnswered(0)
                .questionsCorrect(0)
                .status(StudySession.SessionStatus.ACTIVE)
                .build();

        Question question = Question.builder()
                .questionId("q-1")
                .text("What is O(n log n)?")
                .correctAnswer("Merge sort time complexity")
                .build();

        when(valueOps.get(contains("session:"))).thenReturn(session);
        when(valueOps.get(contains("question:"))).thenReturn(question);
        when(claudeService.validateAnswer(any(), any(), any())).thenReturn(true);

        SessionService.AnswerResult result = sessionService.submitAnswer("s-1", "q-1", "merge sort");

        assertTrue(result.correct());
        assertEquals(2, result.unlockedApps().size());
        assertTrue(result.unlockedApps().contains("com.instagram.ios"));
    }
}
