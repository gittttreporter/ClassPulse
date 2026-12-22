import SwiftUI
import FirebaseCore
import GoogleSignIn

@main
struct ClassPulseApp: App {
    @AppStorage("appearanceMode") private var appearanceModeRaw: String = AppAppearanceMode.system.rawValue
    @State private var store = ClassPulseStore()

    init() {
        FirebaseApp.configure()
    }

    private var appearanceMode: AppAppearanceMode {
        AppAppearanceMode(rawValue: appearanceModeRaw) ?? .system
    }

    var body: some Scene {
        WindowGroup {
            RootContentView(appearanceModeRaw: $appearanceModeRaw)
                .environment(store)
                .preferredColorScheme(appearanceMode.colorScheme)
                .onOpenURL { url in
                    GIDSignIn.sharedInstance.handle(url)
                }
                .task {
                    store.bindSessionIfNeeded()
                }
                .onChange(of: store.authService.currentUser?.uid) { _, _ in
                    store.bindSessionIfNeeded()
                }
        }
    }
}

private struct RootContentView: View {
    @Environment(ClassPulseStore.self) private var store
    @Binding var appearanceModeRaw: String

    var body: some View {
        ZStack {
            ClassPulseColors.background.ignoresSafeArea()

            if store.authService.currentUser == nil {
                SignInView()
            } else if store.isLoadingProfile {
                VStack(spacing: 12) {
                    ProgressView()
                    Text("Syncing ClassPulse...")
                        .font(.subheadline)
                        .foregroundStyle(ClassPulseColors.textSecondary)
                }
            } else if store.profile == nil {
                RoleOnboardingView()
            } else {
                MainTabShellView(appearanceModeRaw: $appearanceModeRaw)
            }
        }
        .alert("Notice", isPresented: Binding(
            get: { store.errorMessage != nil },
            set: { if !$0 { store.errorMessage = nil } }
        )) {
            Button("OK", role: .cancel) { store.errorMessage = nil }
        } message: {
            Text(store.errorMessage ?? "")
        }
    }
}

private struct MainTabShellView: View {
    @Environment(ClassPulseStore.self) private var store
    @Binding var appearanceModeRaw: String

    var body: some View {
        @Bindable var bindableStore = store

        VStack(spacing: 0) {
            if !store.networkMonitor.isOnline {
                HStack(spacing: 8) {
                    Image(systemName: "wifi.slash")
                    Text("Offline Mode • Viewing cached assignments")
                        .font(.caption.weight(.medium))
                    Spacer()
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 8)
                .background(ClassPulseColors.tertiaryContainer)
                .foregroundStyle(ClassPulseColors.tertiary)
            }

            TabView(selection: $bindableStore.selectedTab) {
                ForEach(store.availableTabs) { tab in
                    NavigationStack {
                        tabContent(for: tab)
                            .toolbar {
                                ToolbarItem(placement: .topBarTrailing) {
                                    HeaderActionsMenu(appearanceModeRaw: $appearanceModeRaw)
                                }
                            }
                    }
                    .tabItem {
                        Label(tab.label, systemImage: tab.systemImage)
                    }
                    .tag(tab)
                }
            }
            .tint(ClassPulseColors.primary)
        }
    }

    @ViewBuilder
    private func tabContent(for tab: MainTab) -> some View {
        switch tab {
        case .dashboard:
            DashboardView()
        case .homework:
            HomeworkFeedView()
        case .calendar:
            EvaluationsCalendarView()
        case .analytics:
            TeacherAnalyticsView()
        }
    }
}

private struct HeaderActionsMenu: View {
    @Environment(ClassPulseStore.self) private var store
    @Binding var appearanceModeRaw: String

    var body: some View {
        Menu {
            Picker("Appearance", selection: $appearanceModeRaw) {
                ForEach(AppAppearanceMode.allCases) { mode in
                    Text(mode.label).tag(mode.rawValue)
                }
            }
            Divider()
            Button(role: .destructive) {
                store.authService.signOut()
            } label: {
                Label("Sign Out", systemImage: "rectangle.portrait.and.arrow.right")
            }
        } label: {
            Image(systemName: "ellipsis.circle")
                .font(.title3)
                .foregroundStyle(ClassPulseColors.primary)
        }
        .accessibilityLabel("Account and theme settings")
    }
}
