import Foundation
import FamilyControls
import ManagedSettings
import DeviceActivity

/// Manages Screen Time restrictions using Apple's FamilyControls framework.
/// Called by the app to lock/unlock specific apps based on study session state.
///
/// Flow:
///   1. User starts a study session → lockApps() called with bundle IDs
///   2. User answers a question correctly → backend returns unlockedApps list
///   3. App calls unlockApps() with that list
///   4. Session ends → unlockAll() clears all restrictions
@MainActor
class ScreenTimeManager: ObservableObject {

    static let shared = ScreenTimeManager()

    private let store = ManagedSettingsStore()
    private let center = AuthorizationCenter.shared

    @Published var isAuthorized = false

    private init() {}

    // MARK: - Authorization

    /// Request FamilyControls authorization. Must be called before locking anything.
    /// The system shows a permission prompt the first time.
    func requestAuthorization() async {
        do {
            try await center.requestAuthorization(for: .individual)
            isAuthorized = true
        } catch {
            print("FamilyControls authorization failed: \(error)")
            isAuthorized = false
        }
    }

    // MARK: - Locking

    /// Lock a set of apps by their bundle identifiers.
    /// The user will see a "Screen Time" block screen when opening these apps.
    func lockApps(_ bundleIDs: [String]) {
        guard isAuthorized else { return }

        let tokens = bundleIDs.compactMap { bundleID -> ApplicationToken? in
            // In production: resolve bundle ID to ApplicationToken via FamilyActivityPicker
            // For demo purposes we store tokens after picker selection
            return storedTokens[bundleID]
        }

        var applications = Set<ApplicationToken>()
        tokens.forEach { applications.insert($0) }

        store.shield.applications = applications
    }

    /// Unlock specific apps (called when user answers correctly).
    func unlockApps(_ bundleIDs: [String]) {
        guard var shielded = store.shield.applications else { return }
        let tokensToRemove = bundleIDs.compactMap { storedTokens[$0] }
        tokensToRemove.forEach { shielded.remove($0) }
        store.shield.applications = shielded.isEmpty ? nil : shielded
    }

    /// Remove all restrictions — called when session ends.
    func unlockAll() {
        store.shield.applications = nil
        store.shield.applicationCategories = nil
    }

    // MARK: - Token Storage

    /// In the real app, ApplicationTokens come from FamilyActivityPicker.
    /// This dictionary maps bundle IDs to tokens after the user selects apps.
    private var storedTokens: [String: ApplicationToken] = [:]

    func storeToken(_ token: ApplicationToken, for bundleID: String) {
        storedTokens[bundleID] = token
    }
}
