import type { Timestamp } from 'firebase/firestore';

export type UserRole = 'teacher' | 'student' | 'parent';
export type EvaluationType = 'quiz' | 'exam' | 'project' | 'lab' | 'presentation';
export type ThemeMode = 'system' | 'light' | 'dark';
export type MainTab = 'dashboard' | 'homework' | 'calendar' | 'analytics';

export const USER_ROLE_META: Record<UserRole, { label: string; subtitle: string }> = {
  teacher: {
    label: 'Teacher',
    subtitle: 'Create classes, attach homework resources, share exam samples, and see cohort exams/projects.',
  },
  student: {
    label: 'Student',
    subtitle: 'Join classes with a code, open homework attachments, privately mark finished, and view exam samples.',
  },
  parent: {
    label: 'Parent',
    subtitle: 'Link with your child’s code to track homework completion and upcoming evaluations in real time.',
  },
};

export const EVALUATION_TYPE_META: Record<EvaluationType, { label: string; sharedAcrossSubjects: boolean }> = {
  quiz: { label: 'Quiz', sharedAcrossSubjects: false },
  exam: { label: 'Exam', sharedAcrossSubjects: true },
  project: { label: 'Project', sharedAcrossSubjects: true },
  lab: { label: 'Lab', sharedAcrossSubjects: false },
  presentation: { label: 'Presentation', sharedAcrossSubjects: false },
};

export function isSharedAcrossSubjects(type: EvaluationType): boolean {
  return type === 'exam' || type === 'project';
}

export interface AttachmentItem {
  title: string;
  uri: string;
  raw: string;
  isSafeWebLink: boolean;
  isAndroidDeviceUri: boolean;
}

export function isSafeHttpUrl(rawUri: string): boolean {
  try {
    const parsed = new URL(rawUri.trim());
    return parsed.protocol === 'http:' || parsed.protocol === 'https:';
  } catch {
    return false;
  }
}

export const AttachmentCodec = {
  encode(title: string, uri: string): string {
    const cleanUri = uri.trim().slice(0, 420);
    const fallback = cleanUri.split('/').pop()?.split('?')[0]?.trim() || 'Attachment';
    const cleanTitle = (title.trim().replaceAll('|', ' ') || fallback).slice(0, 75);
    return `${cleanTitle}|${cleanUri}`;
  },

  decode(raw: string): AttachmentItem {
    const trimmed = raw.trim();
    const sepIndex = trimmed.indexOf('|');
    const title =
      sepIndex > 0 && sepIndex < trimmed.length - 1
        ? trimmed.slice(0, sepIndex).trim() || 'Attachment'
        : trimmed.split('/').pop()?.split('?')[0]?.trim() || 'Attachment';
    const uri = sepIndex > 0 && sepIndex < trimmed.length - 1 ? trimmed.slice(sepIndex + 1).trim() : trimmed;
    const isAndroidDeviceUri = uri.toLowerCase().startsWith('content://') || uri.toLowerCase().startsWith('file://');
    return {
      title,
      uri,
      raw: trimmed,
      isSafeWebLink: isSafeHttpUrl(uri),
      isAndroidDeviceUri,
    };
  },

  decodeList(list?: string[]): AttachmentItem[] {
    if (!Array.isArray(list)) return [];
    return list.filter((s) => typeof s === 'string' && s.trim().length > 0).map((s) => this.decode(s));
  },
};

export function normalizeCohortKey(rawGroup: string): string {
  return rawGroup
    .trim()
    .toUpperCase()
    .replace(/[^A-Z0-9]+/g, '_')
    .replace(/^_+|_+$/g, '')
    .slice(0, 40);
}

export interface UserProfile {
  id: string;
  userId: string;
  displayName: string;
  email: string;
  role: UserRole;
  studentCode?: string | null;
  linkedStudentIds: string[];
  linkedParentIds: string[];
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export interface Classroom {
  id: string;
  name: string;
  subject: string;
  section?: string;
  cohortGroup?: string;
  cohortKey?: string;
  classCode: string;
  teacherId: string;
  teacherName: string;
  studentUids: string[];
  parentUids: string[];
  assignmentIds: string[];
  evaluationIds: string[];
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export interface Enrollment {
  id: string;
  classroomId: string;
  classroomName: string;
  subject: string;
  classCode: string;
  teacherId: string;
  teacherName: string;
  studentId: string;
  studentName: string;
  parentUids: string[];
}

export interface Assignment {
  id: string;
  classroomId: string;
  classroomName: string;
  subject: string;
  teacherId: string;
  teacherName: string;
  title: string;
  description: string;
  attachments: string[];
  dueDateMillis: number;
  studentUids: string[];
  parentUids: string[];
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export interface Evaluation {
  id: string;
  classroomId: string;
  classroomName: string;
  subject: string;
  teacherId: string;
  teacherName: string;
  cohortKey?: string;
  title: string;
  evaluationType: EvaluationType;
  notes: string;
  examSampleText?: string;
  examSampleAttachments: string[];
  scheduledDateMillis: number;
  durationMinutes: number;
  studentUids: string[];
  parentUids: string[];
  examProjectTeacherUids: string[];
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export interface HomeworkProgress {
  id: string;
  assignmentId: string;
  classroomId: string;
  studentId: string;
  studentName: string;
  parentUids: string[];
  completed: boolean;
  completedAtMillis: number;
  updatedAt?: Timestamp | null;
}

export interface ParentLink {
  id: string;
  parentId: string;
  studentId: string;
  studentName: string;
  code: string;
}

export function formatShortDate(millis: number): string {
  if (!millis) return '—';
  return new Date(millis).toLocaleDateString(undefined, {
    month: 'short',
    day: 'numeric',
    year: 'numeric',
  });
}

export function formatDateTime(millis: number): string {
  if (!millis) return '—';
  return new Date(millis).toLocaleString(undefined, {
    month: 'short',
    day: 'numeric',
    year: 'numeric',
    hour: 'numeric',
    minute: '2-digit',
  });
}
