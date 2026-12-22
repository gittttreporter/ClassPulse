# ClassPulse Web — Synced Companion App

A responsive **React + TypeScript + Vite** web app in `/web/` that connects to the **exact same Firebase project and named Firestore database** as the Android `ClassPulse` app so teachers, students, and parents stay synchronized in real time across devices.

---

## Quick Start

1. **Register a Web App in Firebase Console**
   - Open your existing Firebase project: **`gen-lang-client-0222920160`**
   - Go to **Project Settings → Your apps → Add app → Web (`</>`)**
   - Copy the generated `apiKey` and `appId`.
   - Under **Authentication → Settings → Authorized domains**, ensure your dev/hosting domain (e.g. `localhost` or your deployed URL) is listed.

2. **Install & Configure**
   ```bash
   cd web
   cp .env.example .env
   # Paste VITE_FIREBASE_API_KEY and VITE_FIREBASE_APP_ID into .env
   npm install
   npm run dev
   ```
   *(Alternatively, leave `.env` blank and paste your Web API Key + Web App ID directly into the in-browser setup form on first load.)*

3. **Shared Named Database (Already Configured)**
   Both `.env.example` and `src/lib/firebase.ts` connect to:
   ```
   ai-studio-android-classpul-b8606959-3d91-4d4e-9c37-f2f42727e63c
   ```
   All security rules in `/firestore.rules` apply identically to Android, iOS, and Web.

---

## Features Synced with Android

- **Google Sign-In & Role Onboarding**: Sign in with the same Google account used on Android to load your existing classes, homework, evaluations, and parent-student links immediately.
- **No Grading / Private Progress**: Students mark homework **Finished** privately (`homeworkProgress`); only the student and linked parents can see completion status (teachers are blocked by Firestore rules).
- **Homework Attachments**: Teachers attach up to 10 labeled `http://` / `https://` resources. Android device-local `content://` files are clearly labeled as Android-only files rather than broken links.
- **Shared Cross-Subject Calendar & Exam Samples**: Teachers see their own evaluations plus **Exams & Projects** scheduled by other teachers sharing the same cohort, including full exam sample text and links.
- **Teacher Analytics**: Workload and resource coverage across subjects without exposing private student completion ticks.
- **Dark Mode, Offline Cache & Alerts**: Persistent Light/Dark/System theme toggle, Firestore IndexedDB multi-tab offline caching, and optional browser deadline notifications.

---

## Deploying with GitHub Pages

The workflow at `/.github/workflows/static.yml` automatically builds `/web` and deploys `/web/dist` to GitHub Pages on every push to `main` touching `web/` (or manually from the **Actions** tab).

1. **Enable GitHub Pages**: In your repository, go to **Settings → Pages → Build and deployment → Source** and choose **GitHub Actions**.
2. **Add Secrets (optional but recommended)**: Go to **Settings → Secrets and variables → Actions → Repository secrets** and add:
   - `VITE_FIREBASE_API_KEY`
   - `VITE_FIREBASE_APP_ID`
   *(The shared project ID and named Firestore database ID are already defaulted in the workflow.)*
3. **Authorize Domain in Firebase Auth**: In Firebase Console → **Authentication → Settings → Authorized domains**, add `<your-github-username>.github.io` so Google Sign-In works on your live site.
