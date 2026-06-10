import Foundation

// MARK: - Models

struct StudySession: Codable, Identifiable {
    let id: String
    let userId: String
    let subject: String
    let difficulty: String
    let status: String
    let blockedApps: [String]
    var questionsAnswered: Int
    var questionsCorrect: Int

    enum CodingKeys: String, CodingKey {
        case id = "sessionId"
        case userId, subject, difficulty, status, blockedApps
        case questionsAnswered, questionsCorrect
    }
}

struct Question: Codable, Identifiable {
    let id: String
    let sessionId: String
    let text: String
    let correctAnswer: String
    let explanation: String

    enum CodingKeys: String, CodingKey {
        case id = "questionId"
        case sessionId, text, correctAnswer, explanation
    }
}

struct AnswerResult: Codable {
    let correct: Bool
    let explanation: String
    let unlockedApps: [String]
}

// MARK: - API Client

/// Communicates with the StudyLock Spring Boot backend.
/// All calls are async/await — no callbacks, no completion handlers.
@MainActor
class APIClient: ObservableObject {

    static let shared = APIClient()

    private let baseURL: String
    private let session: URLSession
    private let decoder: JSONDecoder

    private init() {
        // Read backend URL from Info.plist (set per scheme: dev/staging/prod)
        baseURL = Bundle.main.object(forInfoDictionaryKey: "API_BASE_URL") as? String
            ?? "https://api.studylock.app"
        session = URLSession.shared
        decoder = JSONDecoder()
    }

    // MARK: - Session Lifecycle

    func startSession(userId: String, subject: String,
                      difficulty: String, blockedApps: [String]) async throws -> StudySession {
        let body: [String: Any] = [
            "userId": userId,
            "subject": subject,
            "difficulty": difficulty,
            "blockedApps": blockedApps
        ]
        return try await post("/api/v1/sessions", body: body)
    }

    func getNextQuestion(sessionId: String) async throws -> Question {
        return try await get("/api/v1/sessions/\(sessionId)/question")
    }

    func submitAnswer(sessionId: String, questionId: String, answer: String) async throws -> AnswerResult {
        let body: [String: Any] = ["questionId": questionId, "answer": answer]
        return try await post("/api/v1/sessions/\(sessionId)/answer", body: body)
    }

    func endSession(sessionId: String) async throws -> StudySession {
        return try await post("/api/v1/sessions/\(sessionId)/end", body: [:])
    }

    // MARK: - Private Helpers

    private func get<T: Decodable>(_ path: String) async throws -> T {
        let url = URL(string: baseURL + path)!
        var request = URLRequest(url: url)
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")

        let (data, response) = try await session.data(for: request)
        try validateResponse(response)
        return try decoder.decode(T.self, from: data)
    }

    private func post<T: Decodable>(_ path: String, body: [String: Any]) async throws -> T {
        let url = URL(string: baseURL + path)!
        var request = URLRequest(url: url)
        request.httpMethod = "POST"
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.httpBody = try JSONSerialization.data(withJSONObject: body)

        let (data, response) = try await session.data(for: request)
        try validateResponse(response)
        return try decoder.decode(T.self, from: data)
    }

    private func validateResponse(_ response: URLResponse) throws {
        guard let http = response as? HTTPURLResponse,
              (200...299).contains(http.statusCode) else {
            let code = (response as? HTTPURLResponse)?.statusCode ?? -1
            throw APIError.httpError(code)
        }
    }

    enum APIError: LocalizedError {
        case httpError(Int)
        var errorDescription: String? {
            if case .httpError(let code) = self { return "HTTP \(code)" }
            return "Unknown error"
        }
    }
}
