import SwiftUI
import FamilyControls

struct SessionView: View {
    let subject: String
    let difficulty: String
    let activitySelection: FamilyActivitySelection

    @StateObject private var viewModel = SessionViewModel()
    @Environment(\.dismiss) private var dismiss

    // Hardcoded userId for demo — in production use Firebase Auth
    private let userId = "demo-user-001"

    var body: some View {
        VStack(spacing: 20) {
            if viewModel.isLoading && viewModel.currentQuestion == nil {
                ProgressView("Starting session...")
                    .padding(.top, 60)
            } else if let question = viewModel.currentQuestion {
                questionCard(question)
            }

            if let result = viewModel.answerResult {
                resultBanner(result)
            }

            Spacer()

            endButton
        }
        .padding()
        .navigationTitle(subject)
        .navigationBarTitleDisplayMode(.inline)
        .navigationBarBackButtonHidden(true)
        .task {
            let blockedBundleIDs = activitySelection.applications
                .compactMap { $0.bundleIdentifier }
            await viewModel.startSession(
                userId: userId,
                subject: subject,
                difficulty: difficulty,
                blockedApps: blockedBundleIDs
            )
        }
        .alert("Error", isPresented: .constant(viewModel.errorMessage != nil)) {
            Button("OK") { viewModel.errorMessage = nil }
        } message: {
            Text(viewModel.errorMessage ?? "")
        }
        .onChange(of: viewModel.sessionEnded) { _, ended in
            if ended { dismiss() }
        }
    }

    // MARK: - Subviews

    private func questionCard(_ question: Question) -> some View {
        VStack(alignment: .leading, spacing: 16) {
            Text("Question")
                .font(.caption.uppercased())
                .foregroundStyle(.secondary)

            Text(question.text)
                .font(.title3.weight(.medium))

            TextField("Your answer...", text: $viewModel.userAnswer, axis: .vertical)
                .textFieldStyle(.roundedBorder)
                .lineLimit(3...6)

            Button(action: {
                Task { await viewModel.submitAnswer() }
            }) {
                if viewModel.isLoading {
                    ProgressView()
                        .frame(maxWidth: .infinity)
                } else {
                    Text("Submit Answer")
                        .frame(maxWidth: .infinity)
                }
            }
            .buttonStyle(.borderedProminent)
            .disabled(viewModel.userAnswer.trimmingCharacters(in: .whitespaces).isEmpty
                      || viewModel.isLoading)
        }
        .padding()
        .background(Color(.secondarySystemBackground))
        .clipShape(RoundedRectangle(cornerRadius: 16))
    }

    private func resultBanner(_ result: AnswerResult) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Image(systemName: result.correct ? "checkmark.circle.fill" : "xmark.circle.fill")
                    .foregroundStyle(result.correct ? .green : .red)
                Text(result.correct ? "Correct!" : "Not quite.")
                    .font(.headline)
            }

            Text(result.explanation)
                .font(.subheadline)
                .foregroundStyle(.secondary)

            if result.correct && !result.unlockedApps.isEmpty {
                Text("Apps unlocked: \(result.unlockedApps.count)")
                    .font(.caption)
                    .foregroundStyle(.green)
            }

            if result.correct {
                Button("Next Question") {
                    Task { await viewModel.fetchNextQuestion() }
                }
                .buttonStyle(.bordered)
                .padding(.top, 4)
            }
        }
        .padding()
        .background(result.correct ? Color.green.opacity(0.1) : Color.red.opacity(0.1))
        .clipShape(RoundedRectangle(cornerRadius: 12))
    }

    private var endButton: some View {
        Button(role: .destructive, action: {
            Task { await viewModel.endSession() }
        }) {
            Text("End Session")
                .frame(maxWidth: .infinity)
        }
        .buttonStyle(.bordered)
        .padding(.bottom, 16)
    }
}
