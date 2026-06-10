package com.studylock.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

/**
 * Represents a study session. Persisted in Firebase Firestore.
 * Also cached in Redis during an active session for fast question retrieval.
 *
 * Firebase document path: /sessions/{sessionId}
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StudySession {

    private String sessionId;
    private String userId;
    private String subject;          // e.g. "EECS 281", "Organic Chemistry"
    private String difficulty;       // "easy", "medium", "hard"
    private SessionStatus status;
    private List<String> blockedApps;
    private int questionsAnswered;
    private int questionsCorrect;
    private Instant startedAt;
    private Instant endedAt;

    public enum SessionStatus {
        ACTIVE, COMPLETED, ABANDONED
    }
}
