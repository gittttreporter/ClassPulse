import SwiftUI
import AuthenticationServices

struct SignInView: View {
    @Environment(ClassPulseStore.self) private var store
    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        VStack(spacing: 28) {
            Spacer()

            VStack(spacing: 14) {
                ZStack {
                    RoundedRectangle(cornerRadius: 24, style: .continuous)
                        .fill(ClassPulseColors.primaryContainer)
                        .frame(width: 84, height: 84)
                    Image(systemName: "books.vertical.fill")
                        .font(.system(size: 38, weight: .semibold))
                        .foregroundStyle(ClassPulseColors.primary)
                }

                Text("ClassPulse")
                    .font(.system(size: 34, weight: .bold, design: .rounded))
                    .foregroundStyle(ClassPulseColors.textPrimary)

                Text("Classroom pulse, simplified")
                    .font(.title3.weight(.semibold))
                    .foregroundStyle(ClassPulseColors.primary)

                Text("Homework attachments, exam samples, shared class calendars, and parent visibility—synced in real time.")
                    .font(.subheadline)
                    .foregroundStyle(ClassPulseColors.textSecondary)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, 16)
            }

            Spacer()

            VStack(spacing: 12) {
                SignInWithAppleButton(.continue) { request in
                    store.authService.prepareAppleSignInRequest(request)
                } onCompletion: { result in
                    Task {
                        await store.authService.handleAppleSignInCompletion(result)
                    }
                }
                .signInWithAppleButtonStyle(colorScheme == .dark ? .white : .black)
                .frame(height: 52)
                .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                .disabled(store.authService.isSigningIn)

                Button {
                    Task {
                        await store.authService.signInWithGoogle()
                    }
                } label: {
                    HStack(spacing: 10) {
                        Image(systemName: "g.circle.fill")
                            .font(.title3)
                        Text(store.authService.isSigningIn ? "Signing in..." : "Sign in with Google")
                            .font(.headline)
                    }
                    .frame(maxWidth: .infinity)
                    .frame(height: 52)
                    .background(ClassPulseColors.surface)
                    .foregroundStyle(ClassPulseColors.textPrimary)
                    .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                    .overlay(
                        RoundedRectangle(cornerRadius: 14, style: .continuous)
                            .stroke(ClassPulseColors.outline, lineWidth: 1)
                    )
                }
                .disabled(store.authService.isSigningIn)

                if let error = store.authService.authErrorMessage {
                    Text(error)
                        .font(.caption)
                        .foregroundStyle(ClassPulseColors.statusOverdue)
                        .multilineTextAlignment(.center)
                }
            }
            .padding(.horizontal, 24)
            .padding(.bottom, 32)
        }
    }
}

struct RoleOnboardingView: View {
    @Environment(ClassPulseStore.self) private var store
    @State private var selectedRole: UserRole = .student
    @State private var displayName: String = ""

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 20) {
                Text("Choose your role")
                    .font(.system(size: 28, weight: .bold, design: .rounded))
                    .foregroundStyle(ClassPulseColors.textPrimary)

                Text("Your selection customizes your dashboard and keeps student completion status private between students and parents.")
                    .font(.subheadline)
                    .foregroundStyle(ClassPulseColors.textSecondary)

                VStack(alignment: .leading, spacing: 8) {
                    Text("Display Name")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(ClassPulseColors.textSecondary)
                    TextField("Enter your name", text: $displayName)
                        .textFieldStyle(.roundedBorder)
                        .textContentType(.name)
                }

                VStack(spacing: 12) {
                    ForEach(UserRole.allCases) { role in
                        let isSelected = selectedRole == role
                        Button {
                            selectedRole = role
                        } label: {
                            HStack(spacing: 14) {
                                Image(systemName: role.systemImage)
                                    .font(.title2)
                                    .foregroundStyle(isSelected ? ClassPulseColors.primary : ClassPulseColors.textSecondary)
                                    .frame(width: 40)

                                VStack(alignment: .leading, spacing: 4) {
                                    Text(role.label)
                                        .font(.headline)
                                        .foregroundStyle(ClassPulseColors.textPrimary)
                                    Text(role.subtitle)
                                        .font(.caption)
                                        .foregroundStyle(ClassPulseColors.textSecondary)
                                        .multilineTextAlignment(.leading)
                                }

                                Spacer()

                                Image(systemName: isSelected ? "checkmark.circle.fill" : "circle")
                                    .font(.title3)
                                    .foregroundStyle(isSelected ? ClassPulseColors.primary : ClassPulseColors.outline)
                            }
                            .classPulseCard()
                            .overlay(
                                RoundedRectangle(cornerRadius: 16, style: .continuous)
                                    .stroke(isSelected ? ClassPulseColors.primary : .clear, lineWidth: 2)
                            )
                        }
                        .buttonStyle(.plain)
                    }
                }

                Button {
                    let finalName = displayName.trimmingCharacters(in: .whitespacesAndNewlines)
                    Task {
                        await store.completeOnboarding(
                            role: selectedRole,
                            displayName: finalName.isEmpty ? "User" : finalName
                        )
                    }
                } label: {
                    Text(store.isMutating ? "Setting up..." : "Continue as \(selectedRole.label)")
                        .font(.headline)
                        .frame(maxWidth: .infinity)
                        .frame(height: 50)
                        .background(ClassPulseColors.primary)
                        .foregroundStyle(ClassPulseColors.onPrimary)
                        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                }
                .disabled(store.isMutating)
            }
            .padding(20)
        }
        .onAppear {
            if displayName.isEmpty {
                displayName = store.authService.currentUser?.displayName ?? ""
            }
        }
    }
}
