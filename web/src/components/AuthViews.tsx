import React, { useState } from 'react';
import { BookOpen, ExternalLink, GraduationCap, KeyRound, LogIn, ShieldCheck, Users } from 'lucide-react';
import {
  getEffectiveFirebaseConfig,
  parseFirebaseConfigSnippet,
  saveRuntimeFirebaseConfig,
  SHARED_DATABASE_ID,
  SHARED_PROJECT_ID,
} from '../lib/firebase';
import { USER_ROLE_META, type UserRole } from '../types/models';

const CONSOLE_SETTINGS_URL = `https://console.firebase.google.com/project/${SHARED_PROJECT_ID}/settings/general`;
const CONSOLE_AUTH_URL = `https://console.firebase.google.com/project/${SHARED_PROJECT_ID}/authentication/settings`;

export const FirebaseSetupView: React.FC = () => {
  const initial = getEffectiveFirebaseConfig();
  const [snippet, setSnippet] = useState('');
  const [apiKey, setApiKey] = useState(initial.apiKey);
  const [appId, setAppId] = useState(initial.appId);
  const [authDomain, setAuthDomain] = useState(initial.authDomain);
  const [projectId, setProjectId] = useState(initial.projectId || SHARED_PROJECT_ID);
  const [storageBucket, setStorageBucket] = useState(initial.storageBucket);
  const [messagingSenderId, setMessagingSenderId] = useState(initial.messagingSenderId);
  const [databaseId, setDatabaseId] = useState(initial.databaseId || SHARED_DATABASE_ID);
  const [error, setError] = useState('');

  const handleSnippetChange = (raw: string) => {
    setSnippet(raw);
    const parsed = parseFirebaseConfigSnippet(raw);
    if (parsed.apiKey) setApiKey(parsed.apiKey);
    if (parsed.appId) setAppId(parsed.appId);
    if (parsed.authDomain) setAuthDomain(parsed.authDomain);
    if (parsed.projectId) setProjectId(parsed.projectId);
    if (parsed.storageBucket) setStorageBucket(parsed.storageBucket);
    if (parsed.messagingSenderId) setMessagingSenderId(parsed.messagingSenderId);
  };

  const handleSave = (e: React.FormEvent) => {
    e.preventDefault();
    if (!apiKey.trim() || !projectId.trim()) {
      setError('API Key and Project ID are required.');
      return;
    }
    saveRuntimeFirebaseConfig({
      apiKey: apiKey.trim(),
      appId: appId.trim(),
      authDomain: authDomain.trim() || `${projectId.trim()}.firebaseapp.com`,
      projectId: projectId.trim(),
      storageBucket: storageBucket.trim() || `${projectId.trim()}.firebasestorage.app`,
      messagingSenderId: messagingSenderId.trim(),
      databaseId: databaseId.trim() || SHARED_DATABASE_ID,
    });
    window.location.reload();
  };

  const currentHost = typeof window !== 'undefined' ? window.location.hostname : 'localhost';

  return (
    <div className="auth-wrapper">
      <form className="auth-card stack" onSubmit={handleSave}>
        <div>
          <div className="brand-mark">
            <KeyRound size={26} />
          </div>
          <h1 className="auth-title" style={{ fontSize: '1.65rem' }}>
            Set Up Firebase Login
          </h1>
          <p className="auth-subhead" style={{ marginBottom: 10 }}>
            Paste your Web App config from Firebase Console for{' '}
            <span className="mono">{SHARED_PROJECT_ID}</span> to enable Google Sign-In and live sync with Android.
          </p>
          <div className="row" style={{ gap: 8 }}>
            <a
              href={CONSOLE_SETTINGS_URL}
              target="_blank"
              rel="noopener noreferrer"
              className="btn btn-tonal btn-sm"
            >
              <ExternalLink size={14} />
              1. Get Web Config
            </a>
            <a
              href={CONSOLE_AUTH_URL}
              target="_blank"
              rel="noopener noreferrer"
              className="btn btn-tonal btn-sm"
            >
              <ExternalLink size={14} />
              2. Authorize “{currentHost}”
            </a>
          </div>
        </div>

        <div className="field">
          <label htmlFor="fb-snippet">Quick Paste firebaseConfig (optional)</label>
          <textarea
            id="fb-snippet"
            className="textarea mono"
            style={{ minHeight: 74, fontSize: '0.8rem' }}
            value={snippet}
            onChange={(e) => handleSnippetChange(e.target.value)}
            placeholder={'const firebaseConfig = {\n  apiKey: "AIza...",\n  appId: "1:..."\n};'}
          />
        </div>

        <div className="field">
          <label htmlFor="fb-api-key">Web API Key</label>
          <input
            id="fb-api-key"
            className="input mono"
            value={apiKey}
            onChange={(e) => setApiKey(e.target.value)}
            placeholder="AIza..."
            required
          />
        </div>

        <div className="field">
          <label htmlFor="fb-app-id">Web App ID (optional, recommended)</label>
          <input
            id="fb-app-id"
            className="input mono"
            value={appId}
            onChange={(e) => setAppId(e.target.value)}
            placeholder="1:188845445411:web:..."
          />
        </div>

        <div className="field">
          <label htmlFor="fb-db-id">Shared Named Firestore Database ID</label>
          <input
            id="fb-db-id"
            className="input mono"
            value={databaseId}
            onChange={(e) => setDatabaseId(e.target.value)}
            required
          />
        </div>

        <details>
          <summary className="muted small" style={{ cursor: 'pointer', fontWeight: 600 }}>
            Advanced project fields (pre-filled from Android)
          </summary>
          <div className="stack" style={{ marginTop: 12 }}>
            <div className="field">
              <label htmlFor="fb-proj">Project ID</label>
              <input id="fb-proj" className="input mono" value={projectId} onChange={(e) => setProjectId(e.target.value)} />
            </div>
            <div className="field">
              <label htmlFor="fb-domain">Auth Domain</label>
              <input id="fb-domain" className="input mono" value={authDomain} onChange={(e) => setAuthDomain(e.target.value)} />
            </div>
            <div className="field">
              <label htmlFor="fb-bucket">Storage Bucket</label>
              <input id="fb-bucket" className="input mono" value={storageBucket} onChange={(e) => setStorageBucket(e.target.value)} />
            </div>
            <div className="field">
              <label htmlFor="fb-sender">Messaging Sender ID</label>
              <input id="fb-sender" className="input mono" value={messagingSenderId} onChange={(e) => setMessagingSenderId(e.target.value)} />
            </div>
          </div>
        </details>

        {error && <p className="error-text" style={{ margin: 0 }}>{error}</p>}

        <button type="submit" className="btn btn-primary" style={{ width: '100%' }}>
          <ShieldCheck size={18} />
          Save & Enable Firebase Login
        </button>
      </form>
    </div>
  );
};

export const SignInView: React.FC<{
  onSignInGoogle: () => Promise<void>;
  onSignInRedirect: () => Promise<void>;
  onResetConfig?: () => void;
  isSigningIn: boolean;
  error: string | null;
}> = ({ onSignInGoogle, onSignInRedirect, onResetConfig, isSigningIn, error }) => (
  <div className="auth-wrapper">
    <div className="auth-card">
      <div className="brand-mark">
        <BookOpen size={28} />
      </div>
      <h1 className="auth-title">ClassPulse</h1>
      <p style={{ color: 'var(--primary)', fontWeight: 700, margin: '0 0 10px' }}>
        Classroom pulse, simplified
      </p>
      <p className="auth-subhead">
        Synced live with your Android app. Assign homework with attachments, share exam samples, coordinate cross-subject
        cohort calendars, and keep student progress private between students and parents.
      </p>

      <div className="stack" style={{ gap: 10 }}>
        <button
          type="button"
          className="btn btn-primary"
          style={{ width: '100%', minHeight: 50 }}
          onClick={onSignInGoogle}
          disabled={isSigningIn}
        >
          <LogIn size={19} />
          {isSigningIn ? 'Signing in...' : 'Sign in with Google'}
        </button>

        <button
          type="button"
          className="btn btn-outline btn-sm"
          style={{ width: '100%' }}
          onClick={onSignInRedirect}
          disabled={isSigningIn}
        >
          Popups blocked? Use redirect sign-in
        </button>
      </div>

      {error && (
        <div
          className="card"
          style={{
            marginTop: 14,
            padding: 12,
            boxShadow: 'none',
            background: 'var(--status-overdue-bg)',
            borderColor: 'var(--status-overdue)',
          }}
        >
          <p className="error-text" style={{ margin: 0, lineHeight: 1.45 }}>
            {error}
          </p>
          <a
            href={CONSOLE_AUTH_URL}
            target="_blank"
            rel="noopener noreferrer"
            className="small"
            style={{ display: 'inline-flex', alignItems: 'center', gap: 5, marginTop: 8, color: 'var(--status-overdue)', fontWeight: 700 }}
          >
            <ExternalLink size={13} />
            Open Firebase Auth Settings
          </a>
        </div>
      )}

      <div className="row-between" style={{ marginTop: 22 }}>
        <span className="muted small">Database: {SHARED_DATABASE_ID.slice(0, 26)}…</span>
        {onResetConfig && (
          <button type="button" className="btn btn-tonal btn-sm" onClick={onResetConfig}>
            Edit Config
          </button>
        )}
      </div>
    </div>
  </div>
);

export const RoleOnboardingView: React.FC<{
  initialName: string;
  isSaving: boolean;
  onConfirm: (role: UserRole, displayName: string) => Promise<void>;
}> = ({ initialName, isSaving, onConfirm }) => {
  const [selectedRole, setSelectedRole] = useState<UserRole>('student');
  const [displayName, setDisplayName] = useState(initialName);

  const iconFor = (role: UserRole) => {
    if (role === 'teacher') return <BookOpen size={20} />;
    if (role === 'student') return <GraduationCap size={20} />;
    return <Users size={20} />;
  };

  return (
    <div className="auth-wrapper">
      <div className="auth-card">
        <h1 className="auth-title" style={{ fontSize: '1.75rem' }}>
          Choose your role
        </h1>
        <p className="auth-subhead" style={{ marginBottom: 16 }}>
          Use the same Google account as on Android to automatically sync your existing classes and links.
        </p>

        <div className="field">
          <label htmlFor="onboard-name">Display Name</label>
          <input
            id="onboard-name"
            className="input"
            value={displayName}
            onChange={(e) => setDisplayName(e.target.value)}
            placeholder="Your full name"
            maxLength={80}
          />
        </div>

        <div className="role-grid">
          {(['teacher', 'student', 'parent'] as UserRole[]).map((role) => (
            <button
              key={role}
              type="button"
              className={`role-card ${selectedRole === role ? 'active' : ''}`}
              onClick={() => setSelectedRole(role)}
            >
              <div className="role-icon">{iconFor(role)}</div>
              <div>
                <strong style={{ display: 'block', marginBottom: 3 }}>{USER_ROLE_META[role].label}</strong>
                <span className="muted small" style={{ lineHeight: 1.4, display: 'block' }}>
                  {USER_ROLE_META[role].subtitle}
                </span>
              </div>
            </button>
          ))}
        </div>

        <button
          type="button"
          className="btn btn-primary"
          style={{ width: '100%', minHeight: 50 }}
          disabled={isSaving || !displayName.trim()}
          onClick={() => onConfirm(selectedRole, displayName)}
        >
          {isSaving ? 'Setting up...' : `Continue as ${USER_ROLE_META[selectedRole].label}`}
        </button>
      </div>
    </div>
  );
};
