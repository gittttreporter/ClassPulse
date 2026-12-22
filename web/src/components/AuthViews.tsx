import React, { useState } from 'react';
import { BookOpen, GraduationCap, KeyRound, LogIn, ShieldCheck, Users } from 'lucide-react';
import {
  getEffectiveFirebaseConfig,
  saveRuntimeFirebaseConfig,
  SHARED_DATABASE_ID,
  SHARED_PROJECT_ID,
} from '../lib/firebase';
import { USER_ROLE_META, type UserRole } from '../types/models';

export const FirebaseSetupView: React.FC = () => {
  const initial = getEffectiveFirebaseConfig();
  const [apiKey, setApiKey] = useState(initial.apiKey);
  const [appId, setAppId] = useState(initial.appId);
  const [authDomain, setAuthDomain] = useState(initial.authDomain);
  const [projectId, setProjectId] = useState(initial.projectId || SHARED_PROJECT_ID);
  const [storageBucket, setStorageBucket] = useState(initial.storageBucket);
  const [messagingSenderId, setMessagingSenderId] = useState(initial.messagingSenderId);
  const [databaseId, setDatabaseId] = useState(initial.databaseId || SHARED_DATABASE_ID);
  const [error, setError] = useState('');

  const handleSave = (e: React.FormEvent) => {
    e.preventDefault();
    if (!apiKey.trim() || !appId.trim() || !projectId.trim()) {
      setError('API Key, Project ID, and Web App ID are required.');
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

  return (
    <div className="auth-wrapper">
      <form className="auth-card stack" onSubmit={handleSave}>
        <div>
          <div className="brand-mark">
            <KeyRound size={26} />
          </div>
          <h1 className="auth-title" style={{ fontSize: '1.65rem' }}>
            Connect Shared Firebase Project
          </h1>
          <p className="auth-subhead" style={{ marginBottom: 0 }}>
            Add your Web App keys from Firebase Console (<strong>Project Settings → Add Web App</strong>) for{' '}
            <span className="mono">{SHARED_PROJECT_ID}</span>, or copy <span className="mono">.env.example</span> to{' '}
            <span className="mono">.env</span>.
          </p>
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
          <label htmlFor="fb-app-id">Web App ID</label>
          <input
            id="fb-app-id"
            className="input mono"
            value={appId}
            onChange={(e) => setAppId(e.target.value)}
            placeholder="1:188845445411:web:..."
            required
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
          Save & Connect to ClassPulse
        </button>
      </form>
    </div>
  );
};

export const SignInView: React.FC<{
  onSignInGoogle: () => Promise<void>;
  onResetConfig?: () => void;
  isSigningIn: boolean;
  error: string | null;
}> = ({ onSignInGoogle, onResetConfig, isSigningIn, error }) => (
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

      {error && (
        <p className="error-text" style={{ marginTop: 14, marginBottom: 0 }}>
          {error}
        </p>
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
