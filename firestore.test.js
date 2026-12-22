const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const TEACHER_BIO_UID = "teacher_bio_1";
const TEACHER_MATH_UID = "teacher_math_2";
const STUDENT_UID = "student_uid_1";
const OTHER_STUDENT_UID = "student_uid_2";
const PARENT_UID = "parent_uid_1";
const OTHER_PARENT_UID = "parent_uid_2";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

function pastDate(msOffset = 5000) {
  return new Date(Date.now() - msOffset);
}

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(TEACHER_BIO_UID).get());
  await assertFails(unauth.collection("classrooms").where("teacherId", "==", TEACHER_BIO_UID).get());
  await assertFails(unauth.collection("assignments").where("teacherId", "==", TEACHER_BIO_UID).get());
  await assertFails(unauth.collection("evaluations").where("teacherId", "==", TEACHER_BIO_UID).get());
  await assertFails(unauth.collection("homeworkProgress").where("studentId", "==", STUDENT_UID).get());
});

test("Homework attachments, Exam Samples, Private Homework Progress (Teachers Denied), and Cross-Subject Cohort Calendar", async () => {
  const bioTeacherDb = testEnv.authenticatedContext(TEACHER_BIO_UID).firestore();
  const mathTeacherDb = testEnv.authenticatedContext(TEACHER_MATH_UID).firestore();
  const studentDb = testEnv.authenticatedContext(STUDENT_UID).firestore();
  const otherStudentDb = testEnv.authenticatedContext(OTHER_STUDENT_UID).firestore();
  const parentDb = testEnv.authenticatedContext(PARENT_UID).firestore();
  const otherParentDb = testEnv.authenticatedContext(OTHER_PARENT_UID).firestore();

  const ts = pastDate(10000);
  const cohortKey = "GRADE_10_A";
  const bioClassId = "cls_bio_10a";
  const bioCode = "BIO4821";
  const studentCode = "STU9K3M";
  const assignmentId = "asg_cell_lab";
  const examId = "eval_bio_exam";
  const quizId = "eval_bio_quiz";
  const progressId = `${assignmentId}_${STUDENT_UID}`;

  // 1. Bio Teacher & Math Teacher register in shared Cohort GRADE_10_A
  await assertSucceeds(
    bioTeacherDb.collection("cohorts").doc(cohortKey).set({
      cohortKey,
      displayName: "Grade 10-A",
      teacherUids: [TEACHER_BIO_UID],
      examProjectEvalIds: [],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    mathTeacherDb.collection("cohorts").doc(cohortKey).update({
      teacherUids: [TEACHER_BIO_UID, TEACHER_MATH_UID],
      updatedAt: pastDate(8000),
    })
  );

  // 2. Bio Teacher creates classroom & classCode
  await assertSucceeds(
    bioTeacherDb.collection("classrooms").doc(bioClassId).set({
      name: "AP Biology",
      subject: "Biology",
      section: "Period 2",
      cohortGroup: "Grade 10-A",
      cohortKey,
      classCode: bioCode,
      teacherId: TEACHER_BIO_UID,
      teacherName: "Ms. Rivera",
      studentUids: [],
      parentUids: [],
      assignmentIds: [],
      evaluationIds: [],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    bioTeacherDb.collection("classCodes").doc(bioCode).set({
      code: bioCode,
      classroomId: bioClassId,
      classroomName: "AP Biology",
      subject: "Biology",
      teacherId: TEACHER_BIO_UID,
      teacherName: "Ms. Rivera",
      createdAt: ts,
    })
  );

  // 3. Student joins Bio classroom
  await assertSucceeds(
    studentDb.collection("enrollments").doc(`${bioClassId}_${STUDENT_UID}`).set({
      classroomId: bioClassId,
      classroomName: "AP Biology",
      subject: "Biology",
      classCode: bioCode,
      teacherId: TEACHER_BIO_UID,
      teacherName: "Ms. Rivera",
      studentId: STUDENT_UID,
      studentName: "Alex Chen",
      parentUids: [],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    studentDb.collection("classrooms").doc(bioClassId).update({
      studentUids: [STUDENT_UID],
      lastJoinedClassCode: bioCode,
      updatedAt: pastDate(6000),
    })
  );

  // 4. Bio Teacher creates Homework with attachments (no grading maxPoints)
  await assertSucceeds(
    bioTeacherDb.collection("assignments").doc(assignmentId).set({
      classroomId: bioClassId,
      classroomName: "AP Biology",
      subject: "Biology",
      teacherId: TEACHER_BIO_UID,
      teacherName: "Ms. Rivera",
      title: "Cell Mitosis Worksheet",
      description: "Review the attached study worksheet and diagrams.",
      attachments: ["Mitosis Diagram|https://example.com/mitosis.pdf"],
      dueDateMillis: Date.now() + 86400000,
      studentUids: [STUDENT_UID],
      parentUids: [],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 5. Bio Teacher creates an Exam with Exam Sample & shared cohort teachers, plus a private Quiz
  await assertSucceeds(
    bioTeacherDb.collection("evaluations").doc(examId).set({
      classroomId: bioClassId,
      classroomName: "AP Biology",
      subject: "Biology",
      teacherId: TEACHER_BIO_UID,
      teacherName: "Ms. Rivera",
      cohortKey,
      title: "Midterm Cell Biology Exam",
      evaluationType: "exam",
      notes: "Covers chapters 1–4.",
      examSampleText: "Sample Q1: Compare prophase and anaphase.",
      examSampleAttachments: ["Practice Exam PDF|https://example.com/practice-exam.pdf"],
      scheduledDateMillis: Date.now() + 172800000,
      durationMinutes: 60,
      studentUids: [STUDENT_UID],
      parentUids: [],
      examProjectTeacherUids: [TEACHER_MATH_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Quiz MUST NOT share examProjectTeacherUids with other teachers
  await assertFails(
    bioTeacherDb.collection("evaluations").doc("bad_quiz").set({
      classroomId: bioClassId,
      classroomName: "AP Biology",
      subject: "Biology",
      teacherId: TEACHER_BIO_UID,
      teacherName: "Ms. Rivera",
      cohortKey,
      title: "Pop Quiz",
      evaluationType: "quiz",
      notes: "Quick check",
      examSampleAttachments: [],
      scheduledDateMillis: Date.now() + 172800000,
      durationMinutes: 15,
      studentUids: [STUDENT_UID],
      parentUids: [],
      examProjectTeacherUids: [TEACHER_MATH_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    bioTeacherDb.collection("evaluations").doc(quizId).set({
      classroomId: bioClassId,
      classroomName: "AP Biology",
      subject: "Biology",
      teacherId: TEACHER_BIO_UID,
      teacherName: "Ms. Rivera",
      cohortKey,
      title: "Organelle Quiz",
      evaluationType: "quiz",
      notes: "10-minute warm-up quiz",
      examSampleAttachments: [],
      scheduledDateMillis: Date.now() + 259200000,
      durationMinutes: 15,
      studentUids: [STUDENT_UID],
      parentUids: [],
      examProjectTeacherUids: [],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Math Teacher CAN list Bio Exam via examProjectTeacherUids, and CANNOT read Bio Quiz
  const mathCrossRes = await assertSucceeds(
    mathTeacherDb
      .collection("evaluations")
      .where("examProjectTeacherUids", "array-contains", TEACHER_MATH_UID)
      .get()
  );
  if (mathCrossRes.size !== 1 || mathCrossRes.docs[0].id !== examId) {
    throw new Error("Expected Math teacher to see only Bio exam");
  }
  await assertFails(mathTeacherDb.collection("evaluations").doc(quizId).get());

  // 6. Student checks progress before creation (non-existent doc get), marks homework finished, and toggles; Teacher CANNOT read it!
  await assertFails(bioTeacherDb.collection("homeworkProgress").doc(progressId).get());
  await assertFails(otherStudentDb.collection("homeworkProgress").doc(progressId).get());
  await assertSucceeds(studentDb.collection("homeworkProgress").doc(progressId).get());

  await assertSucceeds(
    studentDb.collection("homeworkProgress").doc(progressId).set({
      assignmentId,
      classroomId: bioClassId,
      studentId: STUDENT_UID,
      studentName: "Alex Chen",
      parentUids: [],
      completed: true,
      completedAtMillis: Date.now(),
      updatedAt: pastDate(2000),
    })
  );

  await assertSucceeds(
    studentDb.collection("homeworkProgress").doc(progressId).update({
      completed: false,
      completedAtMillis: 0,
      parentUids: [],
      updatedAt: pastDate(1800),
    })
  );

  await assertSucceeds(
    studentDb.collection("homeworkProgress").doc(progressId).update({
      completed: true,
      completedAtMillis: Date.now(),
      parentUids: [],
      updatedAt: pastDate(1700),
    })
  );

  // Teacher MUST be denied reading or querying student's finished progress
  await assertFails(bioTeacherDb.collection("homeworkProgress").doc(progressId).get());
  await assertFails(
    bioTeacherDb.collection("homeworkProgress").where("assignmentId", "==", assignmentId).get()
  );
  await assertFails(otherStudentDb.collection("homeworkProgress").doc(progressId).get());

  // 7. Student creates studentLink; Parent links and CAN read homeworkProgress
  await assertSucceeds(
    studentDb.collection("studentLinks").doc(studentCode).set({
      code: studentCode,
      studentId: STUDENT_UID,
      studentName: "Alex Chen",
      classroomIds: [bioClassId],
      assignmentIds: [assignmentId],
      evaluationIds: [examId, quizId],
      progressIds: [progressId],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    parentDb.collection("parentLinks").doc(`${PARENT_UID}_${STUDENT_UID}`).set({
      parentId: PARENT_UID,
      studentId: STUDENT_UID,
      studentName: "Alex Chen",
      code: studentCode,
      createdAt: pastDate(1500),
    })
  );

  await assertSucceeds(
    parentDb.collection("homeworkProgress").doc(progressId).update({
      parentUids: [PARENT_UID],
      updatedAt: pastDate(1000),
    })
  );

  await assertFails(
    otherParentDb.collection("homeworkProgress").doc(progressId).get()
  );

  await assertSucceeds(
    parentDb
      .collection("homeworkProgress")
      .where("parentUids", "array-contains", PARENT_UID)
      .get()
  );
});
