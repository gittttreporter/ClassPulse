import React, { useEffect, useMemo, useState } from 'react';
import {
  getRedirectResult,
  onAuthStateChanged,
  signInWithPopup,
  signInWithRedirect,
  signOut,
  type User,
} from 'firebase/auth';
import {
  BarChart3,
  Bell,
  BookOpen,
  Calendar,
  CheckCircle2,
  Circle,
  Copy,
  LayoutGrid,
  Link2,
  LogOut,
  Monitor,
  Moon,
  Plus,
  Search,
  Sun,
  Trash2,
  UserPlus,
  WifiOff,
} from 'lucide-react';
import {
  clearRuntimeFirebaseConfig,
  formatAuthError,
  getFirebaseClients,
  isFirebaseConfigured,
} from './lib/firebase';
import { checkUpcomingDeadlineAlerts, requestWebNotificationPermission } from './lib/notifications';
import {
  createAssignment,
  createClassroom,
  createEvaluation,
  createUserProfile,
  deleteAssignment,
  deleteEvaluation,
  joinClassroomByCode,
  linkStudentByCode,
  resetProfileForRoleSwitch,
  subscribeAssignments,
  subscribeClassrooms,
  subscribeEvaluations,
  subscribeHomeworkProgress,
  subscribeParentLinks,
  subscribeUserProfile,
  toggleHomeworkFinished,
} from './lib/repository';
import {
  formatShortDate,
  USER_ROLE_META,
  type Assignment,
  type Classroom,
  type Evaluation,
  type EvaluationType,
  type HomeworkProgress,
  type MainTab,
  type ParentLink,
  type ThemeMode,
  type UserProfile,
  type UserRole,
} from './types/models';
import { AnalyticsView } from './components/AnalyticsView';
import { AttachmentChips } from './components/AttachmentChips';
import { FirebaseSetupView, RoleOnboardingView, SignInView } from './components/AuthViews';
import { CalendarView } from './components/CalendarView';
import {
  CreateClassroomModal,
  CreateEvaluationModal,
  CreateHomeworkModal,
  EvaluationDetailModal,
  JoinClassroomModal,
  LinkStudentModal,
} from './components/Modals';

const THEME_STORAGE_KEY = 'classpulse_web_theme_v1';

function applyTheme(mode: ThemeMode): void {
  const root = document.documentElement;
  if (mode === 'system') {
    const prefersDark = window.matchMedia?.('(prefers-color-scheme: dark)').matches;
    root.dataset.theme = prefersDark ? 'dark' : 'light';
  } else {
    root.dataset.theme = mode;
  }
}

export function App() {
  const configured = isFirebaseConfigured();
  const clients = useMemo(() => (configured ? getFirebaseClients() : null), [configured]);

  const [themeMode, setThemeMode] = useState<ThemeMode>(() => {
    const saved = window.localStorage.getItem(THEME_STORAGE_KEY);
    return saved === 'light' || saved === 'dark' ? saved : 'system';
  });
  const [isOnline, setIsOnline] = useState(() => navigator.onLine);

  const [authUser, setAuthUser] = useState<User | null>(null);
  const [authReady, setAuthReady] = useState(!clients);
  const [isSigningIn, setIsSigningIn] = useState(false);
  const [authError, setAuthError] = useState<string | null>(null);

  const [profile, setProfile] = useState<UserProfile | null>(null);
  const [loadingProfile, setLoadingProfile] = useState(false);
  const [isSavingProfile, setIsSavingProfile] = useState(false);

  const [classrooms, setClassrooms] = useState<Classroom[]>([]);
  const [assignments, setAssignments] = useState<Assignment[]>([]);
  const [evaluations, setEvaluations] = useState<Evaluation[]>([]);
  const [progressItems, setProgressItems] = useState<HomeworkProgress[]>([]);
  const [parentLinks, setParentLinks] = useState<ParentLink[]>([]);

  const [tab, setTab] = useState<MainTab>('dashboard');
  const [searchText, setSearchText] = useState('');
  const [classroomFilterId, setClassroomFilterId] = useState<string>('all');

  const [showCreateClass, setShowCreateClass] = useState(false);
  const [showJoinClass, setShowJoinClass] = useState(false);
  const [showLinkStudent, setShowLinkStudent] = useState(false);
  const [showCreateHomework, setShowCreateHomework] = useState(false);
  const [showCreateEvaluation, setShowCreateEvaluation] = useState(false);
  const [selectedEvaluation, setSelectedEvaluation] = useState<Evaluation | null>(null);

  const [toast, setToast] = useState<{ message: string; isError?: boolean } | null>(null);

  const showToast = (message: string, isError = false) => {
    setToast({ message, isError });
  };

  useEffect(() => {
    if (!toast) return;
    const id = window.setTimeout(() => setToast(null), 3500);
    return () => window.clearTimeout(id);
  }, [toast]);

  // Theme & connectivity listeners
  useEffect(() => {
    applyTheme(themeMode);
    window.localStorage.setItem(THEME_STORAGE_KEY, themeMode);
    if (themeMode !== 'system') return;
    const media = window.matchMedia('(prefers-color-scheme: dark)');
    const onChange = () => applyTheme('system');
    media.addEventListener('change', onChange);
    return () => media.removeEventListener('change', onChange);
  }, [themeMode]);

  useEffect(() => {
    const goOnline = () => setIsOnline(true);
    const goOffline = () => setIsOnline(false);
    window.addEventListener('online', goOnline);
    window.addEventListener('offline', goOffline);
    return () => {
      window.removeEventListener('online', goOnline);
      window.removeEventListener('offline', goOffline);
    };
  }, []);

  // Auth subscription + redirect result completion
  useEffect(() => {
    if (!clients) return;
    void getRedirectResult(clients.auth).catch((err) => {
      setAuthError(formatAuthError(err));
    });
    return onAuthStateChanged(clients.auth, (user) => {
      setAuthUser(user);
      setAuthReady(true);
    });
  }, [clients]);

  // Profile subscription
  useEffect(() => {
    if (!clients || !authUser) {
      setProfile(null);
      setLoadingProfile(false);
      return;
    }
    setLoadingProfile(true);
    const unsub = subscribeUserProfile(
      clients.db,
      authUser.uid,
      (loaded) => {
        setProfile(loaded);
        setLoadingProfile(false);
      },
      (err) => {
        setLoadingProfile(false);
        showToast(err.message, true);
      }
    );
    return () => unsub();
  }, [clients, authUser]);

  // Role-scoped data subscriptions
  useEffect(() => {
    if (!clients || !authUser || !profile) {
      setClassrooms([]);
      setAssignments([]);
      setEvaluations([]);
      setProgressItems([]);
      setParentLinks([]);
      return;
    }
    const { db } = clients;
    const uid = authUser.uid;
    const role = profile.role;
    const onErr = (err: Error) => showToast(err.message, true);

    const unsubs = [
      subscribeClassrooms(db, uid, role, setClassrooms, onErr),
      subscribeAssignments(db, uid, role, setAssignments, onErr),
      subscribeEvaluations(db, uid, role, setEvaluations, onErr),
      subscribeHomeworkProgress(db, uid, role, setProgressItems, onErr),
      subscribeParentLinks(db, uid, role, setParentLinks, onErr),
    ];

    return () => unsubs.forEach((u) => u());
  }, [clients, authUser, profile?.role]);

  // Progress lookup map
  const progressByAssignmentId = useMemo(() => {
    const map = new Map<string, HomeworkProgress>();
    for (const entry of progressItems) {
      map.set(entry.assignmentId, entry);
    }
    return map;
  }, [progressItems]);

  // Optional browser deadline reminders for students & parents
  useEffect(() => {
    if (!profile || profile.role === 'teacher') return;
    const completedIds = new Set(progressItems.filter((p) => p.completed).map((p) => p.assignmentId));
    checkUpcomingDeadlineAlerts(assignments, evaluations, completedIds);
  }, [profile, assignments, evaluations, progressItems]);

  const filteredAssignments = useMemo(() => {
    const q = searchText.trim().toLowerCase();
    return assignments.filter((item) => {
      const matchesClass = classroomFilterId === 'all' || item.classroomId === classroomFilterId;
      const matchesSearch =
        !q ||
        item.title.toLowerCase().includes(q) ||
        item.subject.toLowerCase().includes(q) ||
        item.description.toLowerCase().includes(q);
      return matchesClass && matchesSearch;
    });
  }, [assignments, classroomFilterId, searchText]);

  const cycleTheme = () => {
    setThemeMode((prev) => (prev === 'light' ? 'dark' : prev === 'dark' ? 'system' : 'light'));
  };

  const copyText = async (text: string, label: string) => {
    try {
      await navigator.clipboard.writeText(text);
      showToast(`${label} copied: ${text}`);
    } catch {
      showToast(`Code: ${text}`);
    }
  };

  if (!configured || !clients) {
    return <FirebaseSetupView />;
  }

  if (!authReady || loadingProfile) {
    return (
      <div className="auth-wrapper">
        <div className="card stack" style={{ alignItems: 'center', padding: 36 }}>
          <div className="spinner" />
          <span className="muted">Syncing ClassPulse…</span>
        </div>
      </div>
    );
  }

  if (!authUser) {
    return (
      <SignInView
        isSigningIn={isSigningIn}
        error={authError}
        onSignInGoogle={async () => {
          setAuthError(null);
          setIsSigningIn(true);
          try {
            await signInWithPopup(clients.auth, clients.googleProvider);
          } catch (err) {
            const code =
              err && typeof err === 'object' && 'code' in err ? String((err as { code?: unknown }).code) : '';
            if (code === 'auth/popup-blocked' || code === 'auth/operation-not-supported-in-this-browser') {
              setAuthError(formatAuthError(err));
              try {
                await signInWithRedirect(clients.auth, clients.googleProvider);
                return;
              } catch (redirectErr) {
                setAuthError(formatAuthError(redirectErr));
              }
            } else {
              setAuthError(formatAuthError(err));
            }
          } finally {
            setIsSigningIn(false);
          }
        }}
        onSignInRedirect={async () => {
          setAuthError(null);
          setIsSigningIn(true);
          try {
            await signInWithRedirect(clients.auth, clients.googleProvider);
          } catch (err) {
            setAuthError(formatAuthError(err));
            setIsSigningIn(false);
          }
        }}
        onResetConfig={() => {
          clearRuntimeFirebaseConfig();
          window.location.reload();
        }}
      />
    );
  }

  if (!profile) {
    return (
      <RoleOnboardingView
        initialName={authUser.displayName || ''}
        isSaving={isSavingProfile}
        onConfirm={async (role: UserRole, displayName: string) => {
          setIsSavingProfile(true);
          try {
            const created = await createUserProfile(
              clients.db,
              authUser.uid,
              role,
              displayName,
              authUser.email || ''
            );
            setProfile(created);
            showToast(`Welcome to ClassPulse as ${USER_ROLE_META[role].label}!`);
          } catch (err) {
            showToast(err instanceof Error ? err.message : 'Could not save profile.', true);
          } finally {
            setIsSavingProfile(false);
          }
        }}
      />
    );
  }

  const role = profile.role;
  const navItems: { id: MainTab; label: string; icon: React.ReactNode }[] = [
    { id: 'dashboard', label: 'Dashboard', icon: <LayoutGrid size={18} /> },
    { id: 'homework', label: 'Homework', icon: <BookOpen size={18} /> },
    { id: 'calendar', label: 'Calendar', icon: <Calendar size={18} /> },
    ...(role === 'teacher' ? [{ id: 'analytics' as MainTab, label: 'Analytics', icon: <BarChart3 size={18} /> }] : []),
  ];

  const finishedCount = assignments.filter((a) => progressByAssignmentId.get(a.id)?.completed).length;

  const themeIcon = themeMode === 'dark' ? <Moon size={18} /> : themeMode === 'light' ? <Sun size={18} /> : <Monitor size={18} />;

  const renderHomeworkCard = (hw: Assignment) => {
    const progress = progressByAssignmentId.get(hw.id);
    const isFinished = Boolean(progress?.completed);
    const isOverdue = !isFinished && hw.dueDateMillis > 0 && hw.dueDateMillis < Date.now();

    return (
      <article key={hw.id} className="card stack" style={{ gap: 12 }}>
        <div className="row-between">
          <span className="pill pill-secondary">{hw.subject}</span>
          <span className={`pill ${isOverdue ? 'pill-overdue' : 'pill-primary'}`}>
            Due {formatShortDate(hw.dueDateMillis)}
          </span>
        </div>

        <div>
          <h3 style={{ fontSize: '1.08rem', marginBottom: 4 }}>{hw.title}</h3>
          <span className="muted small">
            {hw.classroomName} • {hw.teacherName}
          </span>
        </div>

        {hw.description && (
          <p style={{ margin: 0, lineHeight: 1.5, color: 'var(--text-muted)', whiteSpace: 'pre-wrap' }}>
            {hw.description}
          </p>
        )}

        <AttachmentChips rawAttachments={hw.attachments} />

        <div className="row-between" style={{ marginTop: 2 }}>
          {role === 'student' && (
            <button
              type="button"
              className={`btn btn-sm ${isFinished ? 'btn-finished' : 'btn-primary'}`}
              onClick={async () => {
                try {
                  await toggleHomeworkFinished(
                    clients.db,
                    authUser.uid,
                    profile.displayName,
                    profile.studentCode,
                    parentLinks.map((p) => p.parentId),
                    hw,
                    !isFinished
                  );
                  showToast(!isFinished ? 'Marked finished (private to you & parents).' : 'Marked pending.');
                } catch (err) {
                  showToast(err instanceof Error ? err.message : 'Permission denied.', true);
                }
              }}
            >
              {isFinished ? <CheckCircle2 size={16} /> : <Circle size={16} />}
              {isFinished ? 'Finished' : 'Mark Finished'}
            </button>
          )}

          {role === 'parent' && (
            <span className={`pill ${isFinished ? 'pill-finished' : isOverdue ? 'pill-overdue' : 'pill-pending'}`}>
              {isFinished ? <CheckCircle2 size={14} /> : <Circle size={14} />}
              {isFinished ? 'Finished by Student' : isOverdue ? 'Overdue • Pending' : 'Pending Completion'}
            </span>
          )}

          {role === 'teacher' && (
            <>
              <span className="muted small">Completion status private to students & parents</span>
              <button
                type="button"
                className="btn btn-danger btn-sm"
                onClick={async () => {
                  try {
                    await deleteAssignment(clients.db, hw.id);
                    showToast('Homework deleted.');
                  } catch (err) {
                    showToast(err instanceof Error ? err.message : 'Could not delete.', true);
                  }
                }}
              >
                <Trash2 size={14} />
                Delete
              </button>
            </>
          )}
        </div>
      </article>
    );
  };

  return (
    <div className="app-shell">
      <aside className="sidebar">
        <div className="sidebar-brand">
          <div className="brand-mark sm">
            <BookOpen size={18} />
          </div>
          <div>
            <h2>ClassPulse</h2>
            <div className="sidebar-role">{USER_ROLE_META[role].label}</div>
          </div>
        </div>

        <nav className="nav-list" aria-label="Main navigation">
          {navItems.map((item) => (
            <button
              key={item.id}
              type="button"
              className={`nav-item ${tab === item.id ? 'active' : ''}`}
              onClick={() => setTab(item.id)}
            >
              {item.icon}
              <span>{item.label}</span>
            </button>
          ))}
        </nav>

        <div className="sidebar-footer">
          <div className="user-chip">
            <strong>{profile.displayName}</strong>
            <span>{profile.email}</span>
          </div>
          <div className="row" style={{ gap: 6 }}>
            <button
              type="button"
              className="btn btn-tonal btn-sm"
              style={{ flex: 1 }}
              onClick={async () => {
                if (!window.confirm('Switch role? Your profile record will reset so you can pick a new role.')) return;
                try {
                  await resetProfileForRoleSwitch(clients.db, authUser.uid);
                } catch (err) {
                  showToast(err instanceof Error ? err.message : 'Failed to reset role.', true);
                }
              }}
            >
              Switch Role
            </button>
            <button
              type="button"
              className="icon-btn"
              onClick={() => signOut(clients.auth)}
              aria-label="Sign out"
              title="Sign out"
            >
              <LogOut size={17} />
            </button>
          </div>
        </div>
      </aside>

      <div className="main-area">
        {!isOnline && (
          <div className="offline-banner">
            <WifiOff size={16} />
            <span>Offline Mode • Viewing cached assignments</span>
          </div>
        )}

        <header className="topbar">
          <h1>{navItems.find((n) => n.id === tab)?.label || 'Dashboard'}</h1>
          <div className="topbar-actions">
            {role !== 'teacher' && (
              <button
                type="button"
                className="icon-btn"
                title="Enable browser deadline alerts"
                aria-label="Enable deadline alerts"
                onClick={async () => {
                  const res = await requestWebNotificationPermission();
                  if (res === 'granted') showToast('Browser deadline alerts enabled!');
                  else if (res === 'unsupported') showToast('Browser notifications are not supported.', true);
                  else showToast('Notification permission denied.', true);
                }}
              >
                <Bell size={18} />
              </button>
            )}
            <button
              type="button"
              className="icon-btn"
              title={`Theme: ${themeMode}`}
              aria-label="Toggle theme"
              onClick={cycleTheme}
            >
              {themeIcon}
            </button>
            <button
              type="button"
              className="icon-btn"
              aria-label="Sign out"
              title="Sign out"
              onClick={() => signOut(clients.auth)}
            >
              <LogOut size={18} />
            </button>
          </div>
        </header>

        <main className="content">
          {tab === 'dashboard' && (
            <div className="stack">
              <section className="hero-card">
                <div>
                  <h2 style={{ fontSize: '1.5rem', marginBottom: 4 }}>Welcome back, {profile.displayName}</h2>
                  <p className="muted" style={{ margin: 0 }}>
                    {USER_ROLE_META[role].label} workspace • Synced live with Android
                  </p>
                </div>
                <div className="row">
                  {role === 'teacher' && (
                    <>
                      <button type="button" className="btn btn-primary" onClick={() => setShowCreateClass(true)}>
                        <Plus size={18} />
                        New Class
                      </button>
                      <button
                        type="button"
                        className="btn btn-secondary"
                        disabled={classrooms.length === 0}
                        onClick={() => setShowCreateHomework(true)}
                      >
                        Assign Homework
                      </button>
                    </>
                  )}
                  {role === 'student' && (
                    <button type="button" className="btn btn-primary" onClick={() => setShowJoinClass(true)}>
                      <UserPlus size={18} />
                      Join Class
                    </button>
                  )}
                  {role === 'parent' && (
                    <button type="button" className="btn btn-primary" onClick={() => setShowLinkStudent(true)}>
                      <Link2 size={18} />
                      Link Child Code
                    </button>
                  )}
                </div>
              </section>

              <section className="metrics-grid">
                <div className="metric-card">
                  <div className="metric-value" style={{ color: 'var(--primary)' }}>{classrooms.length}</div>
                  <div className="metric-label">Classrooms</div>
                </div>
                <div className="metric-card">
                  <div className="metric-value" style={{ color: 'var(--secondary)' }}>{assignments.length}</div>
                  <div className="metric-label">Homework Items</div>
                </div>
                {role === 'teacher' ? (
                  <div className="metric-card">
                    <div className="metric-value" style={{ color: 'var(--tertiary)' }}>{evaluations.length}</div>
                    <div className="metric-label">Calendar Events</div>
                  </div>
                ) : (
                  <div className="metric-card">
                    <div className="metric-value" style={{ color: 'var(--status-finished)' }}>{finishedCount}</div>
                    <div className="metric-label">Marked Finished</div>
                  </div>
                )}
              </section>

              {role === 'student' && profile.studentCode && (
                <section className="card row-between">
                  <div>
                    <span className="muted small" style={{ display: 'block', fontWeight: 600 }}>
                      Your Parent Link Code
                    </span>
                    <strong className="mono" style={{ fontSize: '1.25rem', color: 'var(--primary)' }}>
                      {profile.studentCode}
                    </strong>
                  </div>
                  <button
                    type="button"
                    className="btn btn-outline btn-sm"
                    onClick={() => copyText(profile.studentCode!, 'Parent link code')}
                  >
                    <Copy size={15} />
                    Copy Code
                  </button>
                </section>
              )}

              <section className="stack">
                <h3>{role === 'teacher' ? 'Your Classrooms' : 'Enrolled Subjects'}</h3>
                {classrooms.length === 0 ? (
                  <div className="card empty-state">
                    <BookOpen size={30} />
                    <strong>No classrooms yet</strong>
                    <span className="small">
                      {role === 'teacher'
                        ? 'Create a class to get a join code students can enter on Android or Web.'
                        : role === 'student'
                        ? 'Ask your teacher for a class join code to enroll.'
                        : 'Link your child using their Parent Link Code to see their classes.'}
                    </span>
                  </div>
                ) : (
                  <div className="cards-grid">
                    {classrooms.map((room) => (
                      <div key={room.id} className="card stack" style={{ gap: 10 }}>
                        <div className="row-between">
                          <span className="pill pill-secondary">{room.subject}</span>
                          <button
                            type="button"
                            className="code-badge"
                            style={{ border: 'none', cursor: 'pointer' }}
                            onClick={() => copyText(room.classCode, 'Class join code')}
                            title="Copy join code"
                          >
                            {room.classCode}
                            <Copy size={12} />
                          </button>
                        </div>
                        <div>
                          <h4 style={{ fontSize: '1.08rem' }}>{room.name}</h4>
                          <span className="muted small">
                            {room.teacherName}
                            {room.cohortGroup ? ` • Cohort: ${room.cohortGroup}` : ''}
                          </span>
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </section>
            </div>
          )}

          {tab === 'homework' && (
            <div className="stack">
              <div className="filter-bar">
                <div className="search-wrap">
                  <Search size={17} />
                  <input
                    className="input"
                    value={searchText}
                    onChange={(e) => setSearchText(e.target.value)}
                    placeholder="Search homework, subjects, or instructions…"
                  />
                </div>
                <select
                  className="select"
                  style={{ width: 'auto', minWidth: 180 }}
                  value={classroomFilterId}
                  onChange={(e) => setClassroomFilterId(e.target.value)}
                  aria-label="Filter by classroom"
                >
                  <option value="all">All Classes</option>
                  {classrooms.map((c) => (
                    <option key={c.id} value={c.id}>
                      {c.name}
                    </option>
                  ))}
                </select>
                {role === 'teacher' && (
                  <button
                    type="button"
                    className="btn btn-primary"
                    disabled={classrooms.length === 0}
                    onClick={() => setShowCreateHomework(true)}
                  >
                    <Plus size={18} />
                    Assign
                  </button>
                )}
              </div>

              {filteredAssignments.length === 0 ? (
                <div className="card empty-state">
                  <BookOpen size={30} />
                  <strong>No homework found</strong>
                  <span className="small">Assigned homework and study attachments will appear here in real time.</span>
                </div>
              ) : (
                <div className="cards-grid">{filteredAssignments.map(renderHomeworkCard)}</div>
              )}
            </div>
          )}

          {tab === 'calendar' && (
            <CalendarView
              evaluations={evaluations}
              role={role}
              currentUid={authUser.uid}
              canCreate={classrooms.length > 0}
              onScheduleClick={() => setShowCreateEvaluation(true)}
              onSelectEvaluation={setSelectedEvaluation}
            />
          )}

          {tab === 'analytics' && role === 'teacher' && (
            <AnalyticsView
              classrooms={classrooms}
              assignments={assignments}
              evaluations={evaluations}
              currentUid={authUser.uid}
            />
          )}
        </main>
      </div>

      <nav className="mobile-nav" aria-label="Mobile navigation">
        {navItems.map((item) => (
          <button
            key={item.id}
            type="button"
            className={tab === item.id ? 'active' : ''}
            onClick={() => setTab(item.id)}
          >
            {item.icon}
            <span>{item.label}</span>
          </button>
        ))}
      </nav>

      {/* Modals */}
      {showCreateClass && (
        <CreateClassroomModal
          onClose={() => setShowCreateClass(false)}
          onCreate={async (input) => {
            try {
              const code = await createClassroom(clients.db, authUser.uid, profile.displayName, input);
              showToast(`Class created! Join code: ${code}`);
              return true;
            } catch (err) {
              showToast(err instanceof Error ? err.message : 'Failed to create class.', true);
              return false;
            }
          }}
        />
      )}

      {showJoinClass && (
        <JoinClassroomModal
          onClose={() => setShowJoinClass(false)}
          onJoin={async (code) => {
            try {
              const className = await joinClassroomByCode(
                clients.db,
                authUser.uid,
                profile.displayName,
                profile.studentCode,
                parentLinks.map((p) => p.parentId),
                code
              );
              showToast(`Joined ${className}!`);
              return true;
            } catch (err) {
              showToast(err instanceof Error ? err.message : 'Failed to join class.', true);
              return false;
            }
          }}
        />
      )}

      {showLinkStudent && (
        <LinkStudentModal
          onClose={() => setShowLinkStudent(false)}
          onLink={async (code) => {
            try {
              const childName = await linkStudentByCode(clients.db, authUser.uid, code);
              showToast(`Linked with ${childName}!`);
              return true;
            } catch (err) {
              showToast(err instanceof Error ? err.message : 'Failed to link student.', true);
              return false;
            }
          }}
        />
      )}

      {showCreateHomework && (
        <CreateHomeworkModal
          classrooms={classrooms}
          onClose={() => setShowCreateHomework(false)}
          onCreate={async (room, input) => {
            try {
              await createAssignment(clients.db, authUser.uid, profile.displayName, room, input);
              showToast('Homework published!');
              return true;
            } catch (err) {
              showToast(err instanceof Error ? err.message : 'Failed to publish homework.', true);
              return false;
            }
          }}
        />
      )}

      {showCreateEvaluation && (
        <CreateEvaluationModal
          classrooms={classrooms}
          onClose={() => setShowCreateEvaluation(false)}
          onCreate={async (
            room,
            input: {
              title: string;
              evaluationType: EvaluationType;
              notes: string;
              examSampleText: string;
              examSampleAttachments: string[];
              scheduledDateMillis: number;
              durationMinutes: number;
            }
          ) => {
            try {
              await createEvaluation(clients.db, authUser.uid, profile.displayName, room, input);
              showToast('Evaluation scheduled!');
              return true;
            } catch (err) {
              showToast(err instanceof Error ? err.message : 'Failed to schedule evaluation.', true);
              return false;
            }
          }}
        />
      )}

      {selectedEvaluation && (
        <EvaluationDetailModal
          evaluation={selectedEvaluation}
          isExternalSubject={role === 'teacher' && selectedEvaluation.teacherId !== authUser.uid}
          canDelete={role === 'teacher' && selectedEvaluation.teacherId === authUser.uid}
          onDelete={async () => {
            try {
              await deleteEvaluation(clients.db, selectedEvaluation.id);
              showToast('Evaluation deleted.');
            } catch (err) {
              showToast(err instanceof Error ? err.message : 'Could not delete evaluation.', true);
            }
          }}
          onClose={() => setSelectedEvaluation(null)}
        />
      )}

      {toast && (
        <div className={`toast-bar ${toast.isError ? 'error' : ''}`} role="status">
          <span>{toast.message}</span>
        </div>
      )}
    </div>
  );
}
export default App;
