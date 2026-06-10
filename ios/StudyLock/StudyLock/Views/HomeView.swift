import SwiftUI
import FamilyControls

struct HomeView: View {
    @State private var subject = ""
    @State private var difficulty = "medium"
    @State private var showSessionView = false
    @State private var showAppPicker = false
    @State private var activitySelection = FamilyActivitySelection()

    private let difficulties = ["easy", "medium", "hard"]

    var body: some View {
        VStack(spacing: 24) {
            Text("StudyLock")
                .font(.largeTitle.bold())
                .padding(.top, 40)

            Text("Answer questions to unlock your apps.")
                .font(.subheadline)
                .foregroundStyle(.secondary)

            Divider()

            VStack(alignment: .leading, spacing: 8) {
                Text("Subject").font(.headline)
                TextField("e.g. EECS 281, Organic Chemistry", text: $subject)
                    .textFieldStyle(.roundedBorder)
            }
            .padding(.horizontal)

            VStack(alignment: .leading, spacing: 8) {
                Text("Difficulty").font(.headline)
                Picker("Difficulty", selection: $difficulty) {
                    ForEach(difficulties, id: \.self) { d in
                        Text(d.capitalized).tag(d)
                    }
                }
                .pickerStyle(.segmented)
            }
            .padding(.horizontal)

            VStack(alignment: .leading, spacing: 8) {
                Text("Apps to Block").font(.headline)
                Button(action: { showAppPicker = true }) {
                    Label(
                        activitySelection.applications.isEmpty
                            ? "Choose Apps"
                            : "\(activitySelection.applications.count) app(s) selected",
                        systemImage: "apps.iphone"
                    )
                }
                .buttonStyle(.bordered)
            }
            .padding(.horizontal)

            Spacer()

            Button(action: { showSessionView = true }) {
                Text("Start Studying")
                    .font(.headline)
                    .frame(maxWidth: .infinity)
                    .padding()
                    .background(subject.isEmpty ? Color.gray : Color.blue)
                    .foregroundStyle(.white)
                    .clipShape(RoundedRectangle(cornerRadius: 12))
            }
            .disabled(subject.isEmpty)
            .padding(.horizontal)
            .padding(.bottom, 32)
        }
        .familyActivityPicker(isPresented: $showAppPicker, selection: $activitySelection)
        .navigationDestination(isPresented: $showSessionView) {
            SessionView(
                subject: subject,
                difficulty: difficulty,
                activitySelection: activitySelection
            )
        }
    }
}
