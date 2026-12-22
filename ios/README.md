# ClassPulse iOS — Xcode Setup & Shared Firebase Guide

The SwiftUI source files in `/ios/ClassPulse` implement a native iOS 17+ companion app connected to the **exact same Firebase project and named Firestore database** as the Android `ClassPulse` app.

> **Important**: Because this cloud workspace compiles Android APKs, build and run the iOS target in **Xcode 15+ on macOS**. Keeping `/ios/` separate ensures the Android Gradle build stays completely unaffected.

---

## 1. Register the iOS App in Firebase Console

1. Open your existing ClassPulse project in the [Firebase Console](https://console.firebase.google.com/).
2. Click **Project Settings → Your apps → Add app → iOS**.
3. Enter your Apple Bundle Identifier (e.g., `com.classpulse.ios`).
4. Download **`GoogleService-Info.plist`**.
5. Go to **Authentication → Sign-in method**:
   - Ensure **Google** is enabled.
   - Enable **Apple** sign-in so iOS users can sign in with either Apple or Google.

---

## 2. Create the Xcode Project & Import Sources

1. Open **Xcode** on macOS → **File → New → Project → iOS App** (`Interface: SwiftUI`, `Language: Swift`, `Minimum Deployment: iOS 17.0`).
2. Use the same **Bundle Identifier** registered in Firebase.
3. Drag the folders under `/ios/ClassPulse/` (`App`, `Models`, `Services`, `Theme`, `ViewModels`, `Views`) into your Xcode app target, plus **`GoogleService-Info.plist`** (*Copy items if needed*).

---

## 3. Configure Capabilities & URL Schemes

1. Select your App Target → **Signing & Capabilities** → **`+ Capability`** → add **Sign in with Apple**.
2. Select your App Target → **Info → URL Types** → **`+`**:
   - Paste the `REVERSED_CLIENT_ID` value from `GoogleService-Info.plist` into **URL Schemes** (required for Google Sign-In redirect).

---

## 4. Add Swift Package Dependencies (SPM)

In Xcode, open **File → Add Package Dependencies…** and add:

1. **`https://github.com/firebase/firebase-ios-sdk`**
   - Add **`FirebaseAuth`** and **`FirebaseFirestore`** to your app target.
2. **`https://github.com/google/GoogleSignIn-iOS`**
   - Add **`GoogleSignIn`** and **`GoogleSignInSwift`** to your app target.

---

## 5. Shared Named Firestore Database Verification

`ClassPulseService.swift` binds directly to the shared named Firestore instance:

```swift
Firestore.firestore(database: "ai-studio-android-classpul-b8606959-3d91-4d4e-9c37-f2f42727e63c")
```

Do not switch this to `Firestore.firestore()` (default database), or the iOS app will not see classrooms, homework, exam samples, cohorts, or parent-student links created on Android.
