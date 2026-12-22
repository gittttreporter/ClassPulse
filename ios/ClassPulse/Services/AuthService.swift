import Foundation
import AuthenticationServices
import CryptoKit
import FirebaseAuth
import FirebaseCore
import GoogleSignIn
#if canImport(UIKit)
import UIKit
#endif

@MainActor
@Observable
final class AuthService {
    private(set) var currentUser: FirebaseAuth.User?
    private(set) var isSigningIn: Bool = false
    var authErrorMessage: String?

    private var currentNonce: String?
    private var authStateHandle: AuthStateDidChangeListenerHandle?

    init() {
        currentUser = Auth.auth().currentUser
        authStateHandle = Auth.auth().addStateDidChangeListener { [weak self] _, user in
            Task { @MainActor in
                self?.currentUser = user
            }
        }
    }

    deinit {
        if let handle = authStateHandle {
            Auth.auth().removeStateDidChangeListener(handle)
        }
    }

    // MARK: - Sign in with Apple (Nonce + Firebase Credential)

    func prepareAppleSignInRequest(_ request: ASAuthorizationAppleIDRequest) {
        let nonce = randomNonceString()
        currentNonce = nonce
        request.requestedScopes = [.fullName, .email]
        request.nonce = sha256(nonce)
    }

    func handleAppleSignInCompletion(_ result: Result<ASAuthorization, Error>) async {
        authErrorMessage = nil
        isSigningIn = true
        defer { isSigningIn = false }

        do {
            let authorization = try result.get()
            guard let appleIDCredential = authorization.credential as? ASAuthorizationAppleIDCredential,
                  let rawNonce = currentNonce,
                  let identityTokenData = appleIDCredential.identityToken,
                  let idTokenString = String(data: identityTokenData, encoding: .utf8)
            else {
                throw AuthError.invalidAppleCredential
            }

            let credential = OAuthProvider.appleCredential(
                withIDToken: idTokenString,
                rawNonce: rawNonce,
                fullName: appleIDCredential.fullName
            )
            let authResult = try await Auth.auth().signIn(with: credential)

            // Apple only provides fullName on the very first sign-in; persist it onto Firebase User immediately.
            if let fullName = appleIDCredential.fullName {
                let formatted = PersonNameComponentsFormatter().string(from: fullName)
                    .trimmingCharacters(in: .whitespacesAndNewlines)
                if !formatted.isEmpty && (authResult.user.displayName ?? "").isEmpty {
                    let changeRequest = authResult.user.createProfileChangeRequest()
                    changeRequest.displayName = formatted
                    try? await changeRequest.commitChanges()
                }
            }
            currentUser = Auth.auth().currentUser
        } catch {
            authErrorMessage = error.localizedDescription
        }
    }

    // MARK: - Sign in with Google

    func signInWithGoogle() async {
        authErrorMessage = nil
        isSigningIn = true
        defer { isSigningIn = false }

        do {
            guard let clientID = FirebaseApp.app()?.options.clientID else {
                throw AuthError.missingFirebaseClientId
            }
            GIDSignIn.sharedInstance.configuration = GIDConfiguration(clientID: clientID)

            #if canImport(UIKit)
            guard let presentingVC = topViewController() else {
                throw AuthError.missingPresentingController
            }
            let result = try await GIDSignIn.sharedInstance.signIn(withPresenting: presentingVC)
            guard let idToken = result.user.idToken?.tokenString else {
                throw AuthError.missingGoogleToken
            }
            let credential = GoogleAuthProvider.credential(
                withIDToken: idToken,
                accessToken: result.user.accessToken.tokenString
            )
            try await Auth.auth().signIn(with: credential)
            currentUser = Auth.auth().currentUser
            #else
            throw AuthError.missingPresentingController
            #endif
        } catch {
            authErrorMessage = error.localizedDescription
        }
    }

    func signOut() {
        do {
            GIDSignIn.sharedInstance.signOut()
            try Auth.auth().signOut()
            currentUser = nil
        } catch {
            authErrorMessage = error.localizedDescription
        }
    }

    // MARK: - Helpers

    #if canImport(UIKit)
    private func topViewController() -> UIViewController? {
        guard let scene = UIApplication.shared.connectedScenes
            .compactMap({ $0 as? UIWindowScene })
            .first(where: { $0.activationState == .foregroundActive }),
              let root = scene.windows.first(where: { $0.isKeyWindow })?.rootViewController
        else { return nil }
        var current = root
        while let presented = current.presentedViewController {
            current = presented
        }
        return current
    }
    #endif

    private func randomNonceString(length: Int = 32) -> String {
        precondition(length > 0)
        var randomBytes = [UInt8](repeating: 0, count: length)
        let errorCode = SecRandomCopyBytes(kSecRandomDefault, randomBytes.count, &randomBytes)
        if errorCode != errSecSuccess {
            return UUID().uuidString.replacingOccurrences(of: "-", with: "")
        }
        let charset: [Character] = Array("0123456789ABCDEFGHIJKLMNOPQRSTUVXYZabcdefghijklmnopqrstuvwxyz-._")
        return String(randomBytes.map { byte in charset[Int(byte) % charset.count] })
    }

    private func sha256(_ input: String) -> String {
        let inputData = Data(input.utf8)
        let hashed = SHA256.hash(data: inputData)
        return hashed.compactMap { String(format: "%02x", $0) }.joined()
    }
}

enum AuthError: LocalizedError {
    case invalidAppleCredential
    case missingFirebaseClientId
    case missingPresentingController
    case missingGoogleToken

    var errorDescription: String? {
        switch self {
        case .invalidAppleCredential:
            return "Unable to verify your Sign in with Apple token."
        case .missingFirebaseClientId:
            return "Missing GoogleService-Info.plist configuration."
        case .missingPresentingController:
            return "Unable to locate active iOS window for Google Sign-In."
        case .missingGoogleToken:
            return "Google Sign-In did not return an identity token."
        }
    }
}
