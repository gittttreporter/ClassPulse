import type { Assignment, Evaluation } from '../types/models';

const NOTIFIED_KEY = 'classpulse_web_notified_ids_v1';

function loadNotifiedSet(): Set<string> {
  try {
    const raw = window.sessionStorage.getItem(NOTIFIED_KEY);
    if (!raw) return new Set();
    const arr = JSON.parse(raw) as unknown;
    return new Set(Array.isArray(arr) ? arr.filter((s): s is string => typeof s === 'string') : []);
  } catch {
    return new Set();
  }
}

function saveNotifiedSet(set: Set<string>): void {
  try {
    window.sessionStorage.setItem(NOTIFIED_KEY, JSON.stringify(Array.from(set)));
  } catch {
    // Ignore storage quota errors
  }
}

export async function requestWebNotificationPermission(): Promise<NotificationPermission | 'unsupported'> {
  if (typeof window === 'undefined' || !('Notification' in window)) return 'unsupported';
  if (Notification.permission === 'granted') return 'granted';
  return Notification.requestPermission();
}

export function checkUpcomingDeadlineAlerts(
  assignments: Assignment[],
  evaluations: Evaluation[],
  completedIds: Set<string>
): void {
  if (typeof window === 'undefined' || !('Notification' in window)) return;
  if (Notification.permission !== 'granted') return;

  const notified = loadNotifiedSet();
  const now = Date.now();
  const horizon24h = 24 * 60 * 60 * 1000;

  for (const hw of assignments) {
    if (completedIds.has(hw.id)) continue;
    const remaining = hw.dueDateMillis - now;
    const key = `hw_${hw.id}`;
    if (remaining > 0 && remaining <= horizon24h && !notified.has(key)) {
      new Notification(`${hw.subject}: ${hw.title}`, {
        body: `Homework due within 24 hours (${new Date(hw.dueDateMillis).toLocaleString()}).`,
      });
      notified.add(key);
    }
  }

  for (const ev of evaluations) {
    const remaining = ev.scheduledDateMillis - now;
    const key = `ev_${ev.id}`;
    if (remaining > 0 && remaining <= horizon24h && !notified.has(key)) {
      new Notification(`${ev.subject}: ${ev.title}`, {
        body: `Upcoming ${ev.evaluationType} within 24 hours (${new Date(ev.scheduledDateMillis).toLocaleString()}).`,
      });
      notified.add(key);
    }
  }

  saveNotifiedSet(notified);
}
