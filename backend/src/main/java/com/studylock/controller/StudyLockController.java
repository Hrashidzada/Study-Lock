package com.studylock.controller;

import com.studylock.model.Question;
import com.studylock.model.StudySession;
import com.studylock.service.SessionService;
import com.studylock.service.SessionService.AnswerResult;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST API consumed by the StudyLock iOS app.
 *
 * All endpoints are JSON over HTTPS.
 * The iOS app authenticates via a userId header (simplified — in production
 * this would be a Firebase Auth JWT).
 */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class StudyLockController {

    private final SessionService sessionService;

    /**
     * Start a study session.
     * iOS app calls this when the user taps "Start Studying".
     * Returns session ID used for all subsequent calls.
     */
    @PostMapping("/sessions")
    public ResponseEntity<StudySession> startSession(@RequestBody StartSessionRequest request) {
        StudySession session = sessionService.startSession(
                request.userId(),
                request.subject(),
                request.difficulty(),
                request.blockedApps()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(session);
    }

    /**
     * Get the next study question for a session.
     * iOS app calls this to show the unlock question.
     */
    @GetMapping("/sessions/{sessionId}/question")
    public ResponseEntity<Question> getQuestion(@PathVariable String sessionId) {
        return ResponseEntity.ok(sessionService.getNextQuestion(sessionId));
    }

    /**
     * Submit an answer.
     * Returns whether the answer was correct and which apps to unlock.
     * iOS app uses the unlockedApps list to lift Screen Time restrictions.
     */
    @PostMapping("/sessions/{sessionId}/answer")
    public ResponseEntity<AnswerResult> submitAnswer(
            @PathVariable String sessionId,
            @RequestBody AnswerRequest request) {
        return ResponseEntity.ok(
                sessionService.submitAnswer(sessionId, request.questionId(), request.answer())
        );
    }

    /**
     * End a session manually.
     */
    @PostMapping("/sessions/{sessionId}/end")
    public ResponseEntity<StudySession> endSession(@PathVariable String sessionId) {
        return ResponseEntity.ok(sessionService.endSession(sessionId));
    }

    // Request DTOs
    public record StartSessionRequest(
            String userId,
            String subject,
            String difficulty,
            List<String> blockedApps
    ) {}

    public record AnswerRequest(
            String questionId,
            String answer
    ) {}
}
