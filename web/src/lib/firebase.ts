import { initializeApp, getApps, type FirebaseApp } from 'firebase/app';
import {
  browserLocalPersistence,
  getAuth,
  GoogleAuthProvider,
  setPersistence,
  type Auth,
} from 'firebase/auth';
import {
  initializeFirestore,
  persistentLocalCache,
  persistentMultipleTabManager,
  type Firestore,
} from 'firebase/firestore';

export const SHARED_PROJECT_ID = 'gen-lang-client-0222920160';
export const SHARED_DATABASE_ID = 'ai-studio-android-classpul-b8606959-3d91-4d4e-9c37-f2f42727e63c';
const RUNTIME_CONFIG_KEY = 'classpulse_web_firebase_config_v1';

export interface FirebaseWebConfig {
  apiKey: string;
  authDomain: string;
  projectId: string;
  storageBucket: string;
  messagingSenderId: string;
  appId: string;
  databaseId: string;
}

function readStoredConfig(): Partial<FirebaseWebConfig> {
  try {
    const raw = window.localStorage.getItem(RUNTIME_CONFIG_KEY);
    if (!raw) return {};
    const parsed = JSON.parse(raw) as unknown;
    return parsed && typeof parsed === 'object' ? (parsed as Partial<FirebaseWebConfig>) : {};
  } catch {
    return {};
  }
}

export function getEffectiveFirebaseConfig(): FirebaseWebConfig {
  const stored = readStoredConfig();
  return {
    apiKey: (import.meta.env.VITE_FIREBASE_API_KEY || stored.apiKey || '').trim(),
    authDomain: (
      import.meta.env.VITE_FIREBASE_AUTH_DOMAIN ||
      stored.authDomain ||
      `${SHARED_PROJECT_ID}.firebaseapp.com`
    ).trim(),
    projectId: (import.meta.env.VITE_FIREBASE_PROJECT_ID || stored.projectId || SHARED_PROJECT_ID).trim(),
    storageBucket: (
      import.meta.env.VITE_FIREBASE_STORAGE_BUCKET ||
      stored.storageBucket ||
      `${SHARED_PROJECT_ID}.firebasestorage.app`
    ).trim(),
    messagingSenderId: (
      import.meta.env.VITE_FIREBASE_MESSAGING_SENDER_ID ||
      stored.messagingSenderId ||
      '188845445411'
    ).trim(),
    appId: (import.meta.env.VITE_FIREBASE_APP_ID || stored.appId || '').trim(),
    databaseId: (import.meta.env.VITE_FIREBASE_DATABASE_ID || stored.databaseId || SHARED_DATABASE_ID).trim(),
  };
}

export function saveRuntimeFirebaseConfig(config: FirebaseWebConfig): void {
  window.localStorage.setItem(RUNTIME_CONFIG_KEY, JSON.stringify(config));
}

export function clearRuntimeFirebaseConfig(): void {
  window.localStorage.removeItem(RUNTIME_CONFIG_KEY);
}

export function isFirebaseConfigured(): boolean {
  const cfg = getEffectiveFirebaseConfig();
  return Boolean(cfg.apiKey && cfg.authDomain && cfg.projectId && cfg.databaseId);
}

export function parseFirebaseConfigSnippet(raw: string): Partial<FirebaseWebConfig> {
  const extract = (key: string): string | undefined => {
    const match = raw.match(new RegExp(`["']?${key}["']?\\s*[:=]\\s*["']([^"']+)["']`));
    return match?.[1]?.trim();
  };
  const result: Partial<FirebaseWebConfig> = {};
  const fields: (keyof FirebaseWebConfig)[] = [
    'apiKey',
    'authDomain',
    'projectId',
    'storageBucket',
    'messagingSenderId',
    'appId',
  ];
  for (const field of fields) {
    const val = extract(field);
    if (val) result[field] = val;
  }
  return result;
}

export function formatAuthError(err: unknown): string {
  const code =
    err && typeof err === 'object' && 'code' in err && typeof (err as { code?: unknown }).code === 'string'
      ? (err as { code: string }).code
      : '';
  const host = typeof window !== 'undefined' ? window.location.hostname : 'this domain';

  switch (code) {
    case 'auth/unauthorized-domain':
      return `Domain "${host}" is not authorized for Google Sign-In. Add "${host}" in Firebase Console → Authentication → Settings → Authorized domains.`;
    case 'auth/operation-not-allowed':
      return 'Google Sign-In is disabled in Firebase Console. Enable Google under Authentication → Sign-in method.';
    case 'auth/popup-blocked':
      return 'Your browser blocked the sign-in popup. Trying redirect sign-in instead…';
    case 'auth/popup-closed-by-user':
      return 'Sign-in window was closed before completing login. Please try again.';
    case 'auth/api-key-not-valid.-please-pass-a-valid-api-key.':
    case 'auth/invalid-api-key':
      return 'Invalid Firebase Web API Key. Click "Edit Config" and verify your key from Firebase Console.';
    case 'auth/network-request-failed':
      return 'Network error while signing in. Check your internet connection and try again.';
    default:
      return err instanceof Error ? err.message : 'Google Sign-In failed.';
  }
}

export interface FirebaseClients {
  app: FirebaseApp;
  auth: Auth;
  db: Firestore;
  googleProvider: GoogleAuthProvider;
  databaseId: string;
}

let cachedClients: FirebaseClients | null = null;

export function getFirebaseClients(): FirebaseClients | null {
  if (!isFirebaseConfigured()) return null;
  if (cachedClients) return cachedClients;

  const cfg = getEffectiveFirebaseConfig();
  const firebaseOptions: Record<string, string> = {
    apiKey: cfg.apiKey,
    authDomain: cfg.authDomain,
    projectId: cfg.projectId,
    storageBucket: cfg.storageBucket,
    messagingSenderId: cfg.messagingSenderId,
  };
  if (cfg.appId) {
    firebaseOptions.appId = cfg.appId;
  }

  const app = getApps().length > 0 ? getApps()[0] : initializeApp(firebaseOptions);

  const auth = getAuth(app);
  void setPersistence(auth, browserLocalPersistence).catch(() => {
    // Fallback gracefully if storage is restricted (e.g., strict private browsing)
  });

  const db = initializeFirestore(
    app,
    {
      localCache: persistentLocalCache({
        tabManager: persistentMultipleTabManager(),
      }),
    },
    cfg.databaseId
  );

  const googleProvider = new GoogleAuthProvider();
  googleProvider.setCustomParameters({ prompt: 'select_account' });

  cachedClients = { app, auth, db, googleProvider, databaseId: cfg.databaseId };
  return cachedClients;
}
