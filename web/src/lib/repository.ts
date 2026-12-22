import {
  arrayUnion,
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  onSnapshot,
  query,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
  type Firestore,
  type Unsubscribe,
} from 'firebase/firestore';
import {
  isSharedAcrossSubjects,
  normalizeCohortKey,
  type Assignment,
  type Classroom,
  type Enrollment,
  type Evaluation,
  type EvaluationType,
  type HomeworkProgress,
  type ParentLink,
  type UserProfile,
  type UserRole,
} from '../types/models';

const CODE_CHARS = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';

function randomUpperAlnum(length: number): string {
  const bytes = new Uint8Array(length);
  crypto.getRandomValues(bytes);
  let out = '';
  for (let i = 0; i < length; i++) {
    out += CODE_CHARS[bytes[i] % CODE_CHARS.length];
  }
  return out;
}

function asStringArray(value: unknown): string[] {
  return Array.isArray(value) ? value.filter((item): item is string => typeof item === 'string') : [];
}

function mapUserProfile(id: string, data: Record<string, unknown>): UserProfile {
  const roleRaw = typeof data.role === 'string' ? data.role.toLowerCase() : 'student';
  const role: UserRole = roleRaw === 'teacher' || roleRaw === 'parent' ? roleRaw : 'student';
  return {
    id,
    userId: typeof data.userId === 'string' ? data.userId : id,
    displayName: typeof data.displayName === 'string' ? data.displayName : 'User',
    email: typeof data.email === 'string' ? data.email : '',
    role,
    studentCode: typeof data.studentCode === 'string' ? data.studentCode : null,
    linkedStudentIds: asStringArray(data.linkedStudentIds),
    linkedParentIds: asStringArray(data.linkedParentIds),
  };
}

function mapClassroom(id: string, data: Record<string, unknown>): Classroom {
  return {
    id,
    name: typeof data.name === 'string' ? data.name : '',
    subject: typeof data.subject === 'string' ? data.subject : '',
    section: typeof data.section === 'string' ? data.section : '',
    cohortGroup: typeof data.cohortGroup === 'string' ? data.cohortGroup : '',
    cohortKey: typeof data.cohortKey === 'string' ? data.cohortKey : '',
    classCode: typeof data.classCode === 'string' ? data.classCode : '',
    teacherId: typeof data.teacherId === 'string' ? data.teacherId : '',
    teacherName: typeof data.teacherName === 'string' ? data.teacherName : 'Teacher',
    studentUids: asStringArray(data.studentUids),
    parentUids: asStringArray(data.parentUids),
    assignmentIds: asStringArray(data.assignmentIds),
    evaluationIds: asStringArray(data.evaluationIds),
  };
}

function mapAssignment(id: string, data: Record<string, unknown>): Assignment {
  return {
    id,
    classroomId: typeof data.classroomId === 'string' ? data.classroomId : '',
    classroomName: typeof data.classroomName === 'string' ? data.classroomName : '',
    subject: typeof data.subject === 'string' ? data.subject : '',
    teacherId: typeof data.teacherId === 'string' ? data.teacherId : '',
    teacherName: typeof data.teacherName === 'string' ? data.teacherName : 'Teacher',
    title: typeof data.title === 'string' ? data.title : '',
    description: typeof data.description === 'string' ? data.description : '',
    attachments: asStringArray(data.attachments),
    dueDateMillis: typeof data.dueDateMillis === 'number' ? data.dueDateMillis : 0,
    studentUids: asStringArray(data.studentUids),
    parentUids: asStringArray(data.parentUids),
  };
}

function mapEvaluation(id: string, data: Record<string, unknown>): Evaluation {
  const rawType = typeof data.evaluationType === 'string' ? data.evaluationType.toLowerCase() : 'quiz';
  const validTypes: EvaluationType[] = ['quiz', 'exam', 'project', 'lab', 'presentation'];
  const evaluationType: EvaluationType = validTypes.includes(rawType as EvaluationType)
    ? (rawType as EvaluationType)
    : 'quiz';

  return {
    id,
    classroomId: typeof data.classroomId === 'string' ? data.classroomId : '',
    classroomName: typeof data.classroomName === 'string' ? data.classroomName : '',
    subject: typeof data.subject === 'string' ? data.subject : '',
    teacherId: typeof data.teacherId === 'string' ? data.teacherId : '',
    teacherName: typeof data.teacherName === 'string' ? data.teacherName : 'Teacher',
    cohortKey: typeof data.cohortKey === 'string' ? data.cohortKey : '',
    title: typeof data.title === 'string' ? data.title : '',
    evaluationType,
    notes: typeof data.notes === 'string' ? data.notes : '',
    examSampleText: typeof data.examSampleText === 'string' ? data.examSampleText : '',
    examSampleAttachments: asStringArray(data.examSampleAttachments),
    scheduledDateMillis: typeof data.scheduledDateMillis === 'number' ? data.scheduledDateMillis : 0,
    durationMinutes: typeof data.durationMinutes === 'number' ? data.durationMinutes : 45,
    studentUids: asStringArray(data.studentUids),
    parentUids: asStringArray(data.parentUids),
    examProjectTeacherUids: asStringArray(data.examProjectTeacherUids),
  };
}

function mapProgress(id: string, data: Record<string, unknown>): HomeworkProgress {
  return {
    id,
    assignmentId: typeof data.assignmentId === 'string' ? data.assignmentId : '',
    classroomId: typeof data.classroomId === 'string' ? data.classroomId : '',
    studentId: typeof data.studentId === 'string' ? data.studentId : '',
    studentName: typeof data.studentName === 'string' ? data.studentName : 'Student',
    parentUids: asStringArray(data.parentUids),
    completed: Boolean(data.completed),
    completedAtMillis: typeof data.completedAtMillis === 'number' ? data.completedAtMillis : 0,
  };
}

function buildRoleQuery(db: Firestore, collectionName: string, uid: string, role: UserRole) {
  const col = collection(db, collectionName);
  if (role === 'teacher') return query(col, where('teacherId', '==', uid));
  if (role === 'student') {
    if (collectionName === 'enrollments' || collectionName === 'homeworkProgress') {
      return query(col, where('studentId', '==', uid));
    }
    return query(col, where('studentUids', 'array-contains', uid));
  }
  return query(col, where('parentUids', 'array-contains', uid));
}

// --- Real-Time Subscriptions ---

export function subscribeUserProfile(
  db: Firestore,
  uid: string,
  onData: (profile: UserProfile | null) => void,
  onError: (err: Error) => void
): Unsubscribe {
  return onSnapshot(
    doc(db, 'users', uid),
    (snap) => {
      if (!snap.exists()) {
        onData(null);
        return;
      }
      onData(mapUserProfile(snap.id, snap.data() as Record<string, unknown>));
    },
    (err) => onError(err)
  );
}

export function subscribeClassrooms(
  db: Firestore,
  uid: string,
  role: UserRole,
  onData: (items: Classroom[]) => void,
  onError: (err: Error) => void
): Unsubscribe {
  const q = buildRoleQuery(db, 'classrooms', uid, role);
  return onSnapshot(
    q,
    (snap) => {
      const items = snap.docs
        .map((d) => mapClassroom(d.id, d.data() as Record<string, unknown>))
        .sort((a, b) => a.name.localeCompare(b.name));
      onData(items);
    },
    (err) => onError(err)
  );
}

export function subscribeAssignments(
  db: Firestore,
  uid: string,
  role: UserRole,
  onData: (items: Assignment[]) => void,
  onError: (err: Error) => void
): Unsubscribe {
  const q = buildRoleQuery(db, 'assignments', uid, role);
  return onSnapshot(
    q,
    (snap) => {
      const items = snap.docs
        .map((d) => mapAssignment(d.id, d.data() as Record<string, unknown>))
        .sort((a, b) => a.dueDateMillis - b.dueDateMillis);
      onData(items);
    },
    (err) => onError(err)
  );
}

/**
 * Teachers receive BOTH:
 * 1) All evaluations in their own classes (`teacherId == uid`)
 * 2) Exams & Projects scheduled in OTHER subjects for the same cohort (`examProjectTeacherUids array-contains uid`)
 */
export function subscribeEvaluations(
  db: Firestore,
  uid: string,
  role: UserRole,
  onData: (items: Evaluation[]) => void,
  onError: (err: Error) => void
): Unsubscribe {
  if (role !== 'teacher') {
    const q = buildRoleQuery(db, 'evaluations', uid, role);
    return onSnapshot(
      q,
      (snap) => {
        const items = snap.docs
          .map((d) => mapEvaluation(d.id, d.data() as Record<string, unknown>))
          .sort((a, b) => a.scheduledDateMillis - b.scheduledDateMillis);
        onData(items);
      },
      (err) => onError(err)
    );
  }

  let ownItems: Evaluation[] = [];
  let cohortItems: Evaluation[] = [];
  const emitMerged = () => {
    const byId = new Map<string, Evaluation>();
    for (const item of [...ownItems, ...cohortItems]) {
      byId.set(item.id, item);
    }
    const merged = Array.from(byId.values()).sort((a, b) => a.scheduledDateMillis - b.scheduledDateMillis);
    onData(merged);
  };

  const unsubOwn = onSnapshot(
    query(collection(db, 'evaluations'), where('teacherId', '==', uid)),
    (snap) => {
      ownItems = snap.docs.map((d) => mapEvaluation(d.id, d.data() as Record<string, unknown>));
      emitMerged();
    },
    (err) => onError(err)
  );

  const unsubCohort = onSnapshot(
    query(collection(db, 'evaluations'), where('examProjectTeacherUids', 'array-contains', uid)),
    (snap) => {
      cohortItems = snap.docs.map((d) => mapEvaluation(d.id, d.data() as Record<string, unknown>));
      emitMerged();
    },
    (err) => onError(err)
  );

  return () => {
    unsubOwn();
    unsubCohort();
  };
}

/**
 * Private to STUDENT and linked PARENT accounts only.
 * Teachers are blocked from reading homework finished states by Firestore rules.
 */
export function subscribeHomeworkProgress(
  db: Firestore,
  uid: string,
  role: UserRole,
  onData: (items: HomeworkProgress[]) => void,
  onError: (err: Error) => void
): Unsubscribe {
  if (role === 'teacher') {
    onData([]);
    return () => {};
  }
  const q = buildRoleQuery(db, 'homeworkProgress', uid, role);
  return onSnapshot(
    q,
    (snap) => {
      onData(snap.docs.map((d) => mapProgress(d.id, d.data() as Record<string, unknown>)));
    },
    (err) => onError(err)
  );
}

export function subscribeParentLinks(
  db: Firestore,
  uid: string,
  role: UserRole,
  onData: (items: ParentLink[]) => void,
  onError: (err: Error) => void
): Unsubscribe {
  if (role === 'teacher') {
    onData([]);
    return () => {};
  }
  const field = role === 'parent' ? 'parentId' : 'studentId';
  const q = query(collection(db, 'parentLinks'), where(field, '==', uid));
  return onSnapshot(
    q,
    (snap) => {
      onData(
        snap.docs.map((d) => {
          const data = d.data() as Record<string, unknown>;
          return {
            id: d.id,
            parentId: typeof data.parentId === 'string' ? data.parentId : '',
            studentId: typeof data.studentId === 'string' ? data.studentId : '',
            studentName: typeof data.studentName === 'string' ? data.studentName : 'Student',
            code: typeof data.code === 'string' ? data.code : '',
          };
        })
      );
    },
    (err) => onError(err)
  );
}

// --- Profile & Onboarding ---

export async function createUserProfile(
  db: Firestore,
  uid: string,
  role: UserRole,
  displayName: string,
  email: string
): Promise<UserProfile> {
  const cleanName = displayName.trim().slice(0, 80) || 'User';
  const cleanEmail = email.trim().slice(0, 120);
  const studentCode = role === 'student' ? `STU${randomUpperAlnum(5)}` : null;

  const userPayload: Record<string, unknown> = {
    userId: uid,
    displayName: cleanName,
    email: cleanEmail,
    role,
    linkedStudentIds: [],
    linkedParentIds: [],
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };
  if (studentCode) userPayload.studentCode = studentCode;

  await setDoc(doc(db, 'users', uid), userPayload);

  if (studentCode) {
    await setDoc(doc(db, 'studentLinks', studentCode), {
      code: studentCode,
      studentId: uid,
      studentName: cleanName,
      classroomIds: [],
      assignmentIds: [],
      evaluationIds: [],
      progressIds: [],
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  }

  return {
    id: uid,
    userId: uid,
    displayName: cleanName,
    email: cleanEmail,
    role,
    studentCode,
    linkedStudentIds: [],
    linkedParentIds: [],
  };
}

export async function resetProfileForRoleSwitch(db: Firestore, uid: string): Promise<void> {
  await deleteDoc(doc(db, 'users', uid));
}

// --- Teacher Mutations ---

async function joinCohortAndSubscribeToExams(
  db: Firestore,
  uid: string,
  cohortKey: string,
  displayName: string
): Promise<void> {
  const cohortRef = doc(db, 'cohorts', cohortKey);
  const snap = await getDoc(cohortRef);
  if (!snap.exists()) {
    await setDoc(cohortRef, {
      cohortKey,
      displayName: (displayName || cohortKey).slice(0, 40),
      teacherUids: [uid],
      examProjectEvalIds: [],
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
    return;
  }

  await updateDoc(cohortRef, {
    teacherUids: arrayUnion(uid),
    displayName: String(snap.data().displayName || displayName).slice(0, 40),
    updatedAt: serverTimestamp(),
  });

  const existingEvalIds = asStringArray(snap.data().examProjectEvalIds);
  for (const evalId of existingEvalIds) {
    try {
      await updateDoc(doc(db, 'evaluations', evalId), {
        examProjectTeacherUids: arrayUnion(uid),
        updatedAt: serverTimestamp(),
      });
    } catch {
      // Ignore if an older evaluation was deleted or inaccessible
    }
  }
}

export async function createClassroom(
  db: Firestore,
  uid: string,
  teacherName: string,
  input: { name: string; subject: string; section: string; cohortGroup: string }
): Promise<string> {
  const cleanName = input.name.trim().slice(0, 80);
  const cleanSubject = input.subject.trim().slice(0, 60);
  const cleanSection = input.section.trim().slice(0, 40);
  const cleanCohortGroup = input.cohortGroup.trim().slice(0, 40);
  const cohortKey = normalizeCohortKey(cleanCohortGroup);
  const cleanTeacher = teacherName.trim().slice(0, 80) || 'Teacher';

  if (!cleanName || !cleanSubject) {
    throw new Error('Class name and subject are required.');
  }

  const letters = cleanSubject.toUpperCase().replace(/[^A-Z]/g, '');
  const prefix = (letters.slice(0, 3) || 'CLS').padEnd(3, 'C');
  const classCode = `${prefix}${randomUpperAlnum(4)}`;

  const classRef = doc(collection(db, 'classrooms'));
  const payload: Record<string, unknown> = {
    name: cleanName,
    subject: cleanSubject,
    classCode,
    teacherId: uid,
    teacherName: cleanTeacher,
    studentUids: [],
    parentUids: [],
    assignmentIds: [],
    evaluationIds: [],
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };
  if (cleanSection) payload.section = cleanSection;
  if (cleanCohortGroup && cohortKey) {
    payload.cohortGroup = cleanCohortGroup;
    payload.cohortKey = cohortKey;
  }

  await setDoc(classRef, payload);

  await setDoc(doc(db, 'classCodes', classCode), {
    code: classCode,
    classroomId: classRef.id,
    classroomName: cleanName,
    subject: cleanSubject,
    teacherId: uid,
    teacherName: cleanTeacher,
    createdAt: serverTimestamp(),
  });

  if (cohortKey) {
    await joinCohortAndSubscribeToExams(db, uid, cohortKey, cleanCohortGroup);
  }

  return classCode;
}

export async function createAssignment(
  db: Firestore,
  uid: string,
  teacherName: string,
  classroom: Classroom,
  input: { title: string; description: string; attachments: string[]; dueDateMillis: number }
): Promise<string> {
  const cleanTitle = input.title.trim().slice(0, 120);
  const cleanDesc = input.description.trim().slice(0, 2000);
  const cleanAttachments = input.attachments
    .map((a) => a.trim().slice(0, 500))
    .filter(Boolean)
    .slice(0, 10);

  if (!cleanTitle) throw new Error('Assignment title is required.');
  if (!(input.dueDateMillis > 0)) throw new Error('Please choose a valid due date.');

  const enrollSnap = await getDocs(query(collection(db, 'enrollments'), where('teacherId', '==', uid)));
  const classEnrollments = enrollSnap.docs
    .map((d) => d.data() as Enrollment)
    .filter((e) => e.classroomId === classroom.id);

  const studentUids = Array.from(
    new Set([...classroom.studentUids, ...classEnrollments.map((e) => e.studentId)])
  )
    .filter(Boolean)
    .slice(0, 100);
  const parentUids = Array.from(
    new Set([...classroom.parentUids, ...classEnrollments.flatMap((e) => asStringArray(e.parentUids))])
  )
    .filter(Boolean)
    .slice(0, 100);

  const docRef = doc(collection(db, 'assignments'));
  await setDoc(docRef, {
    classroomId: classroom.id,
    classroomName: classroom.name.slice(0, 80),
    subject: classroom.subject.slice(0, 60),
    teacherId: uid,
    teacherName: teacherName.trim().slice(0, 80) || 'Teacher',
    title: cleanTitle,
    description: cleanDesc,
    attachments: cleanAttachments,
    dueDateMillis: Math.round(input.dueDateMillis),
    studentUids,
    parentUids,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });

  await updateDoc(doc(db, 'classrooms', classroom.id), {
    assignmentIds: arrayUnion(docRef.id),
    updatedAt: serverTimestamp(),
  });

  return docRef.id;
}

export async function deleteAssignment(db: Firestore, assignmentId: string): Promise<void> {
  await deleteDoc(doc(db, 'assignments', assignmentId));
}

export async function createEvaluation(
  db: Firestore,
  uid: string,
  teacherName: string,
  classroom: Classroom,
  input: {
    title: string;
    evaluationType: EvaluationType;
    notes: string;
    examSampleText: string;
    examSampleAttachments: string[];
    scheduledDateMillis: number;
    durationMinutes: number;
  }
): Promise<string> {
  const cleanTitle = input.title.trim().slice(0, 120);
  const cleanNotes = input.notes.trim().slice(0, 1000);
  const cleanSampleText = input.examSampleText.trim().slice(0, 3000);
  const cleanSampleAttachments = input.examSampleAttachments
    .map((a) => a.trim().slice(0, 500))
    .filter(Boolean)
    .slice(0, 10);
  const duration = Math.min(Math.max(Math.round(input.durationMinutes), 5), 480);

  if (!cleanTitle) throw new Error('Evaluation title is required.');
  if (!(input.scheduledDateMillis > 0)) throw new Error('Please choose a valid scheduled date.');

  const enrollSnap = await getDocs(query(collection(db, 'enrollments'), where('teacherId', '==', uid)));
  const classEnrollments = enrollSnap.docs
    .map((d) => d.data() as Enrollment)
    .filter((e) => e.classroomId === classroom.id);

  const studentUids = Array.from(
    new Set([...classroom.studentUids, ...classEnrollments.map((e) => e.studentId)])
  )
    .filter(Boolean)
    .slice(0, 100);
  const parentUids = Array.from(
    new Set([...classroom.parentUids, ...classEnrollments.flatMap((e) => asStringArray(e.parentUids))])
  )
    .filter(Boolean)
    .slice(0, 100);

  const cohortKey = classroom.cohortKey || normalizeCohortKey(classroom.cohortGroup || '');
  let sharedTeacherUids: string[] = [];
  if (isSharedAcrossSubjects(input.evaluationType) && cohortKey) {
    try {
      const cohortSnap = await getDoc(doc(db, 'cohorts', cohortKey));
      if (cohortSnap.exists()) {
        sharedTeacherUids = Array.from(
          new Set(asStringArray(cohortSnap.data().teacherUids).filter((id) => id && id !== uid))
        ).slice(0, 50);
      }
    } catch {
      sharedTeacherUids = [];
    }
  }

  const docRef = doc(collection(db, 'evaluations'));
  const payload: Record<string, unknown> = {
    classroomId: classroom.id,
    classroomName: classroom.name.slice(0, 80),
    subject: classroom.subject.slice(0, 60),
    teacherId: uid,
    teacherName: teacherName.trim().slice(0, 80) || classroom.teacherName || 'Teacher',
    title: cleanTitle,
    evaluationType: input.evaluationType,
    notes: cleanNotes,
    examSampleAttachments: cleanSampleAttachments,
    scheduledDateMillis: Math.round(input.scheduledDateMillis),
    durationMinutes: duration,
    studentUids,
    parentUids,
    examProjectTeacherUids: sharedTeacherUids,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };
  if (cohortKey) payload.cohortKey = cohortKey;
  if (cleanSampleText) payload.examSampleText = cleanSampleText;

  await setDoc(docRef, payload);

  await updateDoc(doc(db, 'classrooms', classroom.id), {
    evaluationIds: arrayUnion(docRef.id),
    updatedAt: serverTimestamp(),
  });

  if (isSharedAcrossSubjects(input.evaluationType) && cohortKey) {
    const cohortRef = doc(db, 'cohorts', cohortKey);
    try {
      const snap = await getDoc(cohortRef);
      if (snap.exists()) {
        await updateDoc(cohortRef, {
          teacherUids: arrayUnion(uid),
          examProjectEvalIds: arrayUnion(docRef.id),
          updatedAt: serverTimestamp(),
        });
      } else {
        await setDoc(cohortRef, {
          cohortKey,
          displayName: (classroom.cohortGroup || cohortKey).slice(0, 40),
          teacherUids: [uid],
          examProjectEvalIds: [docRef.id],
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        });
      }
    } catch {
      // Non-fatal cohort sync
    }
  }

  return docRef.id;
}

export async function deleteEvaluation(db: Firestore, evaluationId: string): Promise<void> {
  await deleteDoc(doc(db, 'evaluations', evaluationId));
}

// --- Student Mutations ---

export async function joinClassroomByCode(
  db: Firestore,
  uid: string,
  studentName: string,
  studentCode: string | null | undefined,
  linkedParentIds: string[],
  rawCode: string
): Promise<string> {
  const code = rawCode.trim().toUpperCase();
  if (!/^[A-Z0-9-]{4,16}$/.test(code)) {
    throw new Error('Enter a valid class code (4–16 letters, numbers, or hyphens).');
  }

  const codeSnap = await getDoc(doc(db, 'classCodes', code));
  if (!codeSnap.exists()) {
    throw new Error(`No class found for code ${code}.`);
  }

  const data = codeSnap.data() as Record<string, unknown>;
  const classroomId = String(data.classroomId || '');
  const classroomName = String(data.classroomName || 'Class');
  const subject = String(data.subject || 'General');
  const teacherId = String(data.teacherId || '');
  const teacherName = String(data.teacherName || 'Teacher');
  const cleanName = studentName.trim().slice(0, 80) || 'Student';

  const enrollmentId = `${classroomId}_${uid}`;
  await setDoc(doc(db, 'enrollments', enrollmentId), {
    classroomId,
    classroomName,
    subject,
    classCode: code,
    teacherId,
    teacherName,
    studentId: uid,
    studentName: cleanName,
    parentUids: linkedParentIds.slice(0, 5),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });

  const classroomUpdate: Record<string, unknown> = {
    studentUids: arrayUnion(uid),
    lastJoinedClassCode: code,
    updatedAt: serverTimestamp(),
  };
  if (linkedParentIds.length > 0) {
    classroomUpdate.parentUids = arrayUnion(...linkedParentIds);
  }
  await updateDoc(doc(db, 'classrooms', classroomId), classroomUpdate);

  const classSnap = await getDoc(doc(db, 'classrooms', classroomId));
  const assignmentIds = asStringArray(classSnap.data()?.assignmentIds);
  const evaluationIds = asStringArray(classSnap.data()?.evaluationIds);

  for (const asgId of assignmentIds) {
    try {
      await updateDoc(doc(db, 'assignments', asgId), {
        studentUids: arrayUnion(uid),
        updatedAt: serverTimestamp(),
      });
    } catch {
      // Ignore deleted/inaccessible docs
    }
  }
  for (const evalId of evaluationIds) {
    try {
      await updateDoc(doc(db, 'evaluations', evalId), {
        studentUids: arrayUnion(uid),
        updatedAt: serverTimestamp(),
      });
    } catch {
      // Ignore deleted/inaccessible docs
    }
  }

  if (studentCode) {
    try {
      const linkRef = doc(db, 'studentLinks', studentCode);
      const linkSnap = await getDoc(linkRef);
      if (linkSnap.exists()) {
        const linkUpdate: Record<string, unknown> = {
          classroomIds: arrayUnion(classroomId),
          updatedAt: serverTimestamp(),
        };
        if (assignmentIds.length > 0) linkUpdate.assignmentIds = arrayUnion(...assignmentIds);
        if (evaluationIds.length > 0) linkUpdate.evaluationIds = arrayUnion(...evaluationIds);
        await updateDoc(linkRef, linkUpdate);
      }
    } catch {
      // Non-fatal
    }
  }

  return classroomName;
}

export async function toggleHomeworkFinished(
  db: Firestore,
  uid: string,
  studentName: string,
  studentCode: string | null | undefined,
  linkedParentIds: string[],
  assignment: Assignment,
  completed: boolean
): Promise<void> {
  const progressId = `${assignment.id}_${uid}`;
  const docRef = doc(db, 'homeworkProgress', progressId);
  const mergedParents = Array.from(new Set([...assignment.parentUids, ...linkedParentIds]))
    .filter(Boolean)
    .slice(0, 5);
  const completedAtMillis = completed ? Date.now() : 0;

  const existing = await getDoc(docRef);
  if (existing.exists()) {
    await updateDoc(docRef, {
      completed,
      completedAtMillis,
      parentUids: mergedParents,
      updatedAt: serverTimestamp(),
    });
  } else {
    await setDoc(docRef, {
      assignmentId: assignment.id,
      classroomId: assignment.classroomId,
      studentId: uid,
      studentName: studentName.trim().slice(0, 80) || 'Student',
      parentUids: mergedParents,
      completed,
      completedAtMillis,
      updatedAt: serverTimestamp(),
    });
  }

  if (studentCode) {
    try {
      const linkRef = doc(db, 'studentLinks', studentCode);
      const linkSnap = await getDoc(linkRef);
      if (linkSnap.exists()) {
        await updateDoc(linkRef, {
          progressIds: arrayUnion(progressId),
          assignmentIds: arrayUnion(assignment.id),
          updatedAt: serverTimestamp(),
        });
      }
    } catch {
      // Non-fatal background parent-link sync
    }
  }
}

// --- Parent Mutations ---

export async function linkStudentByCode(db: Firestore, uid: string, rawCode: string): Promise<string> {
  const code = rawCode.trim().toUpperCase();
  if (!/^[A-Z0-9-]{4,20}$/.test(code)) {
    throw new Error('Enter a valid student link code.');
  }

  const linkSnap = await getDoc(doc(db, 'studentLinks', code));
  if (!linkSnap.exists()) {
    throw new Error(`No student found for code ${code}.`);
  }

  const data = linkSnap.data() as Record<string, unknown>;
  const studentId = String(data.studentId || '');
  const studentName = String(data.studentName || 'Student');
  const classroomIds = asStringArray(data.classroomIds);
  const assignmentIds = asStringArray(data.assignmentIds);
  const evaluationIds = asStringArray(data.evaluationIds);
  const progressIds = asStringArray(data.progressIds);

  const parentLinkId = `${uid}_${studentId}`;
  await setDoc(doc(db, 'parentLinks', parentLinkId), {
    parentId: uid,
    studentId,
    studentName,
    code,
    createdAt: serverTimestamp(),
  });

  await updateDoc(doc(db, 'users', uid), {
    linkedStudentIds: arrayUnion(studentId),
    updatedAt: serverTimestamp(),
  });

  for (const classId of classroomIds) {
    try {
      await updateDoc(doc(db, 'enrollments', `${classId}_${studentId}`), {
        parentUids: arrayUnion(uid),
        updatedAt: serverTimestamp(),
      });
    } catch {
      // Ignore
    }
    try {
      await updateDoc(doc(db, 'classrooms', classId), {
        parentUids: arrayUnion(uid),
        lastLinkedStudentId: studentId,
        updatedAt: serverTimestamp(),
      });
    } catch {
      // Ignore
    }
  }

  for (const asgId of assignmentIds) {
    try {
      await updateDoc(doc(db, 'assignments', asgId), {
        parentUids: arrayUnion(uid),
        lastLinkedStudentId: studentId,
        updatedAt: serverTimestamp(),
      });
    } catch {
      // Ignore
    }
  }
  for (const evalId of evaluationIds) {
    try {
      await updateDoc(doc(db, 'evaluations', evalId), {
        parentUids: arrayUnion(uid),
        lastLinkedStudentId: studentId,
        updatedAt: serverTimestamp(),
      });
    } catch {
      // Ignore
    }
  }
  for (const progId of progressIds) {
    try {
      await updateDoc(doc(db, 'homeworkProgress', progId), {
        parentUids: arrayUnion(uid),
        updatedAt: serverTimestamp(),
      });
    } catch {
      // Ignore
    }
  }

  return studentName;
}
