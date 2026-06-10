import Foundation
import SwiftUI

/// ViewModel for the active study session screen.
/// Coordinates between APIClient (backend) and ScreenTimeManager (device).
@MainActor
class SessionViewModel: ObservableObject {

    @Published var session: StudySession?
    @Published var currentQuestion: Question?
    @Published var answerResult: AnswerResult?
    @Published var userAnswer: String = ""
    @Published var isLoading = false
    @Published var errorMessage: String?
    @Published var sessionEnded = false

    private let api = APIClient.shared
    private let screenTime = ScreenTimeManager.shared

    // MARK: - Session Lifecycle

    func startSession(userId: String, subject: String,
                      difficulty: String, blockedApps: [String]) async {
        isLoading = true
        defer { isLoading = false }

        do {
            // 1. Lock the apps immediately via Screen Time
            screenTime.lockApps(blockedApps)

            // 2. Create session on backend
            session = try await api.startSession(
                userId: userId,
                subject: subject,
                difficulty: difficulty,
                blockedApps: blockedApps
            )

            // 3. Fetch the first question
            await fetchNextQuestion()

        } catch {
            errorMessage = "Failed to start session: \(error.localizedDescription)"
            screenTime.unlockAll() // Don't leave apps locked if session failed
        }
    }

    func fetchNextQuestion() async {
        guard let sessionId = session?.id else { return }
        isLoading = true
        defer { isLoading = false }

        do {
            currentQuestion = try await api.getNextQuestion(sessionId: sessionId)
            answerResult = nil
            userAnswer = ""
        } catch {
            errorMessage = "Failed to get question: \(error.localizedDescription)"
        }
    }

    func submitAnswer() async {
        guard let sessionId = session?.id,
              let question = currentQuestion,
              !userAnswer.trimmingCharacters(in: .whitespaces).isEmpty else { return }

        isLoading = true
        defer { isLoading = false }

        do {
            let result = try await api.submitAnswer(
                sessionId: sessionId,
                questionId: question.id,
                answer: userAnswer
            )
            answerResult = result

            if result.correct {
                // Unlock the apps the user earned back
                screenTime.unlockApps(result.unlockedApps)
            }

        } catch {
            errorMessage = "Failed to submit answer: \(error.localizedDescription)"
        }
    }

    func endSession() async {
        guard let sessionId = session?.id else { return }

        do {
            session = try await api.endSession(sessionId: sessionId)
            screenTime.unlockAll()
            sessionEnded = true
        } catch {
            errorMessage = "Failed to end session: \(error.localizedDescription)"
        }
    }
}
