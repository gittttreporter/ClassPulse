import Foundation
import FirebaseAuth
import FirebaseFirestore

final class ClassPulseService {
    /// CRITICAL: Must match the Android project's named Firestore database ID so both platforms sync seamlessly.
    static let sharedDatabaseID = "ai-studio-android-classpul-b8606959-3d91-4d4e-9c37-f2f42727e63c"

    private let db: Firestore

    init() {
        let firestore = Firestore.firestore(database: Self.sharedDatabaseID)
        let settings = firestore.settings
        settings.cacheSettings = PersistentCacheSettings(sizeBytes: NSNumber(value: 100 * 1024 * 1024))
        firestore.settings = settings
        self.db = firestore
    }

    private func requireUid() throws -> String {
        guard let uid = Auth.auth().currentUser?.uid, !uid.isEmpty else {
            throw NSError(domain: "ClassPulse", code: 401, userInfo: [
                NSLocalizedDescriptionKey: "Please sign in before accessing ClassPulse data."
            ])
        }
        return uid
    }

    // MARK: - Real-time Streams

    func streamUserProfile(uid: String) -> AsyncThrowingStream<UserProfile?, Error> {
        let docRef = db.collection("users").document(uid)
        return AsyncThrowingStream { continuation in
            let listener = docRef.addSnapshotListener(includeMetadataChanges: false) { snapshot, error in
                if let error {
                    continuation.finish(throwing: error)
                    return
                }
                guard let snapshot, snapshot.exists else {
                    continuation.yield(nil)
                    return
                }
                do {
                    let profile = try snapshot.data(as: UserProfile.self, serverTimestampBehavior: .estimate)
                    continuation.yield(profile)
                } catch {
                    continuation.finish(throwing: error)
                }
            }
            continuation.onTermination = { _ in listener.remove() }
        }
    }

    func streamClassrooms(uid: String, role: UserRole) -> AsyncThrowingStream<[Classroom], Error> {
        streamQuery(buildRoleQuery(collection: "classrooms", uid: uid, role: role)) { list in
            list.sorted { $0.name.localizedCaseInsensitiveCompare($1.name) == .orderedAscending }
        }
    }

    func streamAssignments(uid: String, role: UserRole) -> AsyncThrowingStream<[Assignment], Error> {
        streamQuery(buildRoleQuery(collection: "assignments", uid: uid, role: role)) { list in
            list.sorted { $0.dueDateMillis < $1.dueDateMillis }
        }
    }

    /// Teachers observe both their own evaluations AND exams/projects from other teachers sharing a cohort.
    func streamEvaluations(uid: String, role: UserRole) -> AsyncThrowingStream<[Evaluation], Error> {
        if role != .teacher {
            return streamQuery(buildRoleQuery(collection: "evaluations", uid: uid, role: role)) { list in
                list.sorted { $0.scheduledDateMillis < $1.scheduledDateMillis }
            }
        }

        return AsyncThrowingStream { continuation in
            var ownList: [Evaluation] = []
            var cohortList: [Evaluation] = []

            func emitMerged() {
                var byId: [String: Evaluation] = [:]
                for item in ownList + cohortList {
                    let key = item.resolvedId
                    if !key.isEmpty { byId[key] = item }
                }
                let merged = byId.values.sorted { $0.scheduledDateMillis < $1.scheduledDateMillis }
                continuation.yield(merged)
            }

            let ownListener = db.collection("evaluations")
                .whereField("teacherId", isEqualTo: uid)
                .addSnapshotListener { snap, error in
                    if let error {
                        continuation.finish(throwing: error)
                        return
                    }
                    ownList = snap?.documents.compactMap {
                        try? $0.data(as: Evaluation.self, serverTimestampBehavior: .estimate)
                    } ?? []
                    emitMerged()
                }

            let cohortListener = db.collection("evaluations")
                .whereField("examProjectTeacherUids", arrayContains: uid)
                .addSnapshotListener { snap, error in
                    if let error {
                        continuation.finish(throwing: error)
                        return
                    }
                    cohortList = snap?.documents.compactMap {
                        try? $0.data(as: Evaluation.self, serverTimestampBehavior: .estimate)
                    } ?? []
                    emitMerged()
                }

            continuation.onTermination = { _ in
                ownListener.remove()
                cohortListener.remove()
            }
        }
    }

    /// Strictly limited to Students and Linked Parents. Teachers are prevented from reading completion progress.
    func streamHomeworkProgress(uid: String, role: UserRole) -> AsyncThrowingStream<[HomeworkProgress], Error> {
        if role == .teacher {
            return AsyncThrowingStream { continuation in
                continuation.yield([])
                continuation.finish()
            }
        }
        return streamQuery(buildRoleQuery(collection: "homeworkProgress", uid: uid, role: role)) { $0 }
    }

    func streamParentLinks(uid: String, role: UserRole) -> AsyncThrowingStream<[ParentLink], Error> {
        let field = (role == .parent) ? "parentId" : "studentId"
        let query = db.collection("parentLinks").whereField(field, isEqualTo: uid)
        return streamQuery(query) { $0 }
    }

    private func buildRoleQuery(collection: String, uid: String, role: UserRole) -> Query {
        let col = db.collection(collection)
        switch role {
        case .teacher:
            return col.whereField("teacherId", isEqualTo: uid)
        case .student:
            if collection == "enrollments" || collection == "homeworkProgress" {
                return col.whereField("studentId", isEqualTo: uid)
            }
            return col.whereField("studentUids", arrayContains: uid)
        case .parent:
            return col.whereField("parentUids", arrayContains: uid)
        }
    }

    private func streamQuery<T: Decodable>(
        _ query: Query,
        transform: @escaping ([T]) -> [T]
    ) -> AsyncThrowingStream<[T], Error> {
        AsyncThrowingStream { continuation in
            let listener = query.addSnapshotListener { snap, error in
                if let error {
                    continuation.finish(throwing: error)
                    return
                }
                let decoded = snap?.documents.compactMap {
                    try? $0.data(as: T.self, serverTimestampBehavior: .estimate)
                } ?? []
                continuation.yield(transform(decoded))
            }
            continuation.onTermination = { _ in listener.remove() }
        }
    }

    // MARK: - Profile & Onboarding

    func createUserProfile(role: UserRole, displayName: String, email: String) async throws -> UserProfile {
        let uid = try requireUid()
        let cleanName = String(displayName.trimmingCharacters(in: .whitespacesAndNewlines).prefix(80))
        let cleanEmail = String(email.trimmingCharacters(in: .whitespacesAndNewlines).prefix(120))
        let studentCode = role == .student ? "STU\(randomUpperAlnum(5))" : nil

        var payload: [String: Any] = [
            "userId": uid,
            "displayName": cleanName.isEmpty ? "User" : cleanName,
            "email": cleanEmail,
            "role": role.rawValue,
            "linkedStudentIds": [String](),
            "linkedParentIds": [String](),
            "createdAt": FieldValue.serverTimestamp(),
            "updatedAt": FieldValue.serverTimestamp()
        ]
        if let studentCode {
            payload["studentCode"] = studentCode
        }
        try await db.collection("users").document(uid).setData(payload)

        if let studentCode {
            try await db.collection("studentLinks").document(studentCode).setData([
                "code": studentCode,
                "studentId": uid,
                "studentName": cleanName.isEmpty ? "Student" : cleanName,
                "classroomIds": [String](),
                "assignmentIds": [String](),
                "evaluationIds": [String](),
                "progressIds": [String](),
                "createdAt": FieldValue.serverTimestamp(),
                "updatedAt": FieldValue.serverTimestamp()
            ])
        }

        return UserProfile(
            id: uid,
            userId: uid,
            displayName: cleanName.isEmpty ? "User" : cleanName,
            email: cleanEmail,
            role: role.rawValue,
            studentCode: studentCode
        )
    }

    // MARK: - Teacher Actions

    func createClassroom(
        name: String,
        subject: String,
        section: String,
        cohortGroup: String,
        teacherName: String
    ) async throws {
        let uid = try requireUid()
        let cleanName = String(name.trimmingCharacters(in: .whitespacesAndNewlines).prefix(80))
        let cleanSubject = String(subject.trimmingCharacters(in: .whitespacesAndNewlines).prefix(60))
        let cleanSection = String(section.trimmingCharacters(in: .whitespacesAndNewlines).prefix(40))
        let cleanCohort = String(cohortGroup.trimmingCharacters(in: .whitespacesAndNewlines).prefix(40))
        let cohortKey = CohortNormalizer.normalize(cleanCohort)
        let cleanTeacher = String((teacherName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "Teacher" : teacherName).prefix(80))

        let letters = cleanSubject.uppercased().filter { $0.isASCII && $0.isLetter }
        let prefix = String(letters.prefix(3)).padding(toLength: 3, withPad: "C", startingAt: 0)
        let classCode = "\(prefix)\(randomUpperAlnum(4))"

        let classroomRef = db.collection("classrooms").document()
        var payload: [String: Any] = [
            "name": cleanName,
            "subject": cleanSubject,
            "classCode": classCode,
            "teacherId": uid,
            "teacherName": cleanTeacher,
            "studentUids": [String](),
            "parentUids": [String](),
            "assignmentIds": [String](),
            "evaluationIds": [String](),
            "createdAt": FieldValue.serverTimestamp(),
            "updatedAt": FieldValue.serverTimestamp()
        ]
        if !cleanSection.isEmpty { payload["section"] = cleanSection }
        if !cleanCohort.isEmpty && !cohortKey.isEmpty {
            payload["cohortGroup"] = cleanCohort
            payload["cohortKey"] = cohortKey
        }
        try await classroomRef.setData(payload)

        try await db.collection("classCodes").document(classCode).setData([
            "code": classCode,
            "classroomId": classroomRef.documentID,
            "classroomName": cleanName,
            "subject": cleanSubject,
            "teacherId": uid,
            "teacherName": cleanTeacher,
            "createdAt": FieldValue.serverTimestamp()
        ])

        if !cohortKey.isEmpty {
            try await joinCohortAndSubscribe(uid: uid, cohortKey: cohortKey, displayName: cleanCohort)
        }
    }

    private func joinCohortAndSubscribe(uid: String, cohortKey: String, displayName: String) async throws {
        let cohortRef = db.collection("cohorts").document(cohortKey)
        let snap = try await cohortRef.getDocument()
        if !snap.exists {
            try await cohortRef.setData([
                "cohortKey": cohortKey,
                "displayName": String((displayName.isEmpty ? cohortKey : displayName).prefix(40)),
                "teacherUids": [uid],
                "examProjectEvalIds": [String](),
                "createdAt": FieldValue.serverTimestamp(),
                "updatedAt": FieldValue.serverTimestamp()
            ])
        } else {
            try await cohortRef.updateData([
                "teacherUids": FieldValue.arrayUnion([uid]),
                "updatedAt": FieldValue.serverTimestamp()
            ])
            let existingEvalIds = snap.get("examProjectEvalIds") as? [String] ?? []
            for evalId in existingEvalIds {
                try? await db.collection("evaluations").document(evalId).updateData([
                    "examProjectTeacherUids": FieldValue.arrayUnion([uid]),
                    "updatedAt": FieldValue.serverTimestamp()
                ])
            }
        }
    }

    func createAssignment(
        classroom: Classroom,
        teacherName: String,
        title: String,
        description: String,
        attachments: [String],
        dueDate: Date
    ) async throws {
        let uid = try requireUid()
        let classId = classroom.resolvedId
        let dueMillis = Int64(dueDate.timeIntervalSince1970 * 1000)

        let enrollSnap = try await db.collection("enrollments")
            .whereField("teacherId", isEqualTo: uid)
            .getDocuments()
        let classEnrollments = enrollSnap.documents
            .compactMap { try? $0.data(as: Enrollment.self) }
            .filter { $0.classroomId == classId }

        let studentUids = Array(Set(classroom.studentUids + classEnrollments.map(\.studentId))).prefix(100)
        let parentUids = Array(Set(classroom.parentUids + classEnrollments.flatMap(\.parentUids))).prefix(100)

        let docRef = db.collection("assignments").document()
        try await docRef.setData([
            "classroomId": classId,
            "classroomName": String(classroom.name.prefix(80)),
            "subject": String(classroom.subject.prefix(60)),
            "teacherId": uid,
            "teacherName": String(teacherName.prefix(80)),
            "title": String(title.trimmingCharacters(in: .whitespacesAndNewlines).prefix(120)),
            "description": String(description.trimmingCharacters(in: .whitespacesAndNewlines).prefix(2000)),
            "attachments": Array(attachments.prefix(10)),
            "dueDateMillis": dueMillis,
            "studentUids": Array(studentUids),
            "parentUids": Array(parentUids),
            "createdAt": FieldValue.serverTimestamp(),
            "updatedAt": FieldValue.serverTimestamp()
        ])

        try await db.collection("classrooms").document(classId).updateData([
            "assignmentIds": FieldValue.arrayUnion([docRef.documentID]),
            "updatedAt": FieldValue.serverTimestamp()
        ])
    }

    func createEvaluation(
        classroom: Classroom,
        teacherName: String,
        title: String,
        type: EvaluationType,
        notes: String,
        examSampleText: String,
        examSampleAttachments: [String],
        scheduledDate: Date,
        durationMinutes: Int64
    ) async throws {
        let uid = try requireUid()
        let classId = classroom.resolvedId
        let scheduledMillis = Int64(scheduledDate.timeIntervalSince1970 * 1000)
        let cohortKey = classroom.resolvedCohortKey

        let enrollSnap = try await db.collection("enrollments")
            .whereField("teacherId", isEqualTo: uid)
            .getDocuments()
        let classEnrollments = enrollSnap.documents
            .compactMap { try? $0.data(as: Enrollment.self) }
            .filter { $0.classroomId == classId }

        let studentUids = Array(Set(classroom.studentUids + classEnrollments.map(\.studentId))).prefix(100)
        let parentUids = Array(Set(classroom.parentUids + classEnrollments.flatMap(\.parentUids))).prefix(100)

        var sharedTeacherUids: [String] = []
        if type.isSharedAcrossSubjects && !cohortKey.isEmpty {
            let cohortSnap = try? await db.collection("cohorts").document(cohortKey).getDocument()
            let members = (cohortSnap?.get("teacherUids") as? [String]) ?? []
            sharedTeacherUids = Array(Set(members.filter { !$0.isEmpty && $0 != uid }).prefix(50))
        }

        let docRef = db.collection("evaluations").document()
        var payload: [String: Any] = [
            "classroomId": classId,
            "classroomName": String(classroom.name.prefix(80)),
            "subject": String(classroom.subject.prefix(60)),
            "teacherId": uid,
            "teacherName": String(teacherName.prefix(80)),
            "title": String(title.trimmingCharacters(in: .whitespacesAndNewlines).prefix(120)),
            "evaluationType": type.rawValue,
            "notes": String(notes.trimmingCharacters(in: .whitespacesAndNewlines).prefix(1000)),
            "examSampleAttachments": Array(examSampleAttachments.prefix(10)),
            "scheduledDateMillis": scheduledMillis,
            "durationMinutes": min(max(durationMinutes, 5), 480),
            "studentUids": Array(studentUids),
            "parentUids": Array(parentUids),
            "examProjectTeacherUids": sharedTeacherUids,
            "createdAt": FieldValue.serverTimestamp(),
            "updatedAt": FieldValue.serverTimestamp()
        ]
        if !cohortKey.isEmpty { payload["cohortKey"] = cohortKey }
        let cleanSample = String(examSampleText.trimmingCharacters(in: .whitespacesAndNewlines).prefix(3000))
        if !cleanSample.isEmpty { payload["examSampleText"] = cleanSample }

        try await docRef.setData(payload)

        try await db.collection("classrooms").document(classId).updateData([
            "evaluationIds": FieldValue.arrayUnion([docRef.documentID]),
            "updatedAt": FieldValue.serverTimestamp()
        ])

        if type.isSharedAcrossSubjects && !cohortKey.isEmpty {
            let cohortRef = db.collection("cohorts").document(cohortKey)
            let snap = try? await cohortRef.getDocument()
            if snap?.exists == true {
                try? await cohortRef.updateData([
                    "teacherUids": FieldValue.arrayUnion([uid]),
                    "examProjectEvalIds": FieldValue.arrayUnion([docRef.documentID]),
                    "updatedAt": FieldValue.serverTimestamp()
                ])
            } else {
                try? await cohortRef.setData([
                    "cohortKey": cohortKey,
                    "displayName": String((classroom.cohortGroup ?? cohortKey).prefix(40)),
                    "teacherUids": [uid],
                    "examProjectEvalIds": [docRef.documentID],
                    "createdAt": FieldValue.serverTimestamp(),
                    "updatedAt": FieldValue.serverTimestamp()
                ])
            }
        }
    }

    // MARK: - Student Actions

    func joinClassroomByCode(
        rawCode: String,
        studentName: String,
        studentCode: String?,
        linkedParentIds: [String]
    ) async throws {
        let uid = try requireUid()
        let code = rawCode.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        let codeSnap = try await db.collection("classCodes").document(code).getDocument()
        guard codeSnap.exists,
              let classroomId = codeSnap.get("classroomId") as? String else {
            throw NSError(domain: "ClassPulse", code: 404, userInfo: [
                NSLocalizedDescriptionKey: "No class found for code \(code)."
            ])
        }

        let classroomName = codeSnap.get("classroomName") as? String ?? "Class"
        let subject = codeSnap.get("subject") as? String ?? "General"
        let teacherId = codeSnap.get("teacherId") as? String ?? ""
        let teacherName = codeSnap.get("teacherName") as? String ?? "Teacher"
        let enrollmentId = "\(classroomId)_\(uid)"

        try await db.collection("enrollments").document(enrollmentId).setData([
            "classroomId": classroomId,
            "classroomName": classroomName,
            "subject": subject,
            "classCode": code,
            "teacherId": teacherId,
            "teacherName": teacherName,
            "studentId": uid,
            "studentName": String(studentName.prefix(80)),
            "parentUids": Array(linkedParentIds.prefix(5)),
            "createdAt": FieldValue.serverTimestamp(),
            "updatedAt": FieldValue.serverTimestamp()
        ])

        var classroomUpdate: [String: Any] = [
            "studentUids": FieldValue.arrayUnion([uid]),
            "lastJoinedClassCode": code,
            "updatedAt": FieldValue.serverTimestamp()
        ]
        if !linkedParentIds.isEmpty {
            classroomUpdate["parentUids"] = FieldValue.arrayUnion(linkedParentIds)
        }
        try await db.collection("classrooms").document(classroomId).updateData(classroomUpdate)

        let classSnap = try await db.collection("classrooms").document(classroomId).getDocument()
        let assignmentIds = classSnap.get("assignmentIds") as? [String] ?? []
        let evaluationIds = classSnap.get("evaluationIds") as? [String] ?? []

        for asgId in assignmentIds {
            try? await db.collection("assignments").document(asgId).updateData([
                "studentUids": FieldValue.arrayUnion([uid]),
                "updatedAt": FieldValue.serverTimestamp()
            ])
        }
        for evalId in evaluationIds {
            try? await db.collection("evaluations").document(evalId).updateData([
                "studentUids": FieldValue.arrayUnion([uid]),
                "updatedAt": FieldValue.serverTimestamp()
            ])
        }

        if let studentCode, !studentCode.isEmpty {
            var linkUpdate: [String: Any] = [
                "classroomIds": FieldValue.arrayUnion([classroomId]),
                "updatedAt": FieldValue.serverTimestamp()
            ]
            if !assignmentIds.isEmpty { linkUpdate["assignmentIds"] = FieldValue.arrayUnion(assignmentIds) }
            if !evaluationIds.isEmpty { linkUpdate["evaluationIds"] = FieldValue.arrayUnion(evaluationIds) }
            try? await db.collection("studentLinks").document(studentCode).updateData(linkUpdate)
        }
    }

    func toggleHomeworkFinished(
        assignment: Assignment,
        studentName: String,
        studentCode: String?,
        linkedParentIds: [String],
        completed: Bool
    ) async throws {
        let uid = try requireUid()
        let assignmentId = assignment.resolvedId
        let progressId = "\(assignmentId)_\(uid)"
        let docRef = db.collection("homeworkProgress").document(progressId)

        let mergedParents = Array(Set(assignment.parentUids + linkedParentIds).filter { !$0.isEmpty }.prefix(5))
        let nowMillis = completed ? Int64(Date().timeIntervalSince1970 * 1000) : 0

        let existing = try await docRef.getDocument()
        if existing.exists {
            try await docRef.updateData([
                "completed": completed,
                "completedAtMillis": nowMillis,
                "parentUids": mergedParents,
                "updatedAt": FieldValue.serverTimestamp()
            ])
        } else {
            try await docRef.setData([
                "assignmentId": assignmentId,
                "classroomId": assignment.classroomId,
                "studentId": uid,
                "studentName": String(studentName.prefix(80)),
                "parentUids": mergedParents,
                "completed": completed,
                "completedAtMillis": nowMillis,
                "updatedAt": FieldValue.serverTimestamp()
            ])
        }

        if let studentCode, !studentCode.isEmpty {
            let linkRef = db.collection("studentLinks").document(studentCode)
            if let snap = try? await linkRef.getDocument(), snap.exists {
                try? await linkRef.updateData([
                    "progressIds": FieldValue.arrayUnion([progressId]),
                    "assignmentIds": FieldValue.arrayUnion([assignmentId]),
                    "updatedAt": FieldValue.serverTimestamp()
                ])
            }
        }
    }

    // MARK: - Parent Actions

    func linkStudentByCode(rawCode: String) async throws {
        let uid = try requireUid()
        let code = rawCode.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        let linkSnap = try await db.collection("studentLinks").document(code).getDocument()
        guard linkSnap.exists,
              let studentId = linkSnap.get("studentId") as? String else {
            throw NSError(domain: "ClassPulse", code: 404, userInfo: [
                NSLocalizedDescriptionKey: "No student found for code \(code)."
            ])
        }

        let studentName = linkSnap.get("studentName") as? String ?? "Student"
        let classroomIds = linkSnap.get("classroomIds") as? [String] ?? []
        let assignmentIds = linkSnap.get("assignmentIds") as? [String] ?? []
        let evaluationIds = linkSnap.get("evaluationIds") as? [String] ?? []
        let progressIds = linkSnap.get("progressIds") as? [String] ?? []

        let parentLinkId = "\(uid)_\(studentId)"
        try await db.collection("parentLinks").document(parentLinkId).setData([
            "parentId": uid,
            "studentId": studentId,
            "studentName": studentName,
            "code": code,
            "createdAt": FieldValue.serverTimestamp()
        ])

        try await db.collection("users").document(uid).updateData([
            "linkedStudentIds": FieldValue.arrayUnion([studentId]),
            "updatedAt": FieldValue.serverTimestamp()
        ])

        for classId in classroomIds {
            try? await db.collection("enrollments").document("\(classId)_\(studentId)").updateData([
                "parentUids": FieldValue.arrayUnion([uid]),
                "updatedAt": FieldValue.serverTimestamp()
            ])
            try? await db.collection("classrooms").document(classId).updateData([
                "parentUids": FieldValue.arrayUnion([uid]),
                "lastLinkedStudentId": studentId,
                "updatedAt": FieldValue.serverTimestamp()
            ])
        }
        for asgId in assignmentIds {
            try? await db.collection("assignments").document(asgId).updateData([
                "parentUids": FieldValue.arrayUnion([uid]),
                "lastLinkedStudentId": studentId,
                "updatedAt": FieldValue.serverTimestamp()
            ])
        }
        for evalId in evaluationIds {
            try? await db.collection("evaluations").document(evalId).updateData([
                "parentUids": FieldValue.arrayUnion([uid]),
                "lastLinkedStudentId": studentId,
                "updatedAt": FieldValue.serverTimestamp()
            ])
        }
        for progId in progressIds {
            try? await db.collection("homeworkProgress").document(progId).updateData([
                "parentUids": FieldValue.arrayUnion([uid]),
                "updatedAt": FieldValue.serverTimestamp()
            ])
        }
    }

    private func randomUpperAlnum(_ count: Int) -> String {
        let chars = Array("ABCDEFGHJKLMNPQRSTUVWXYZ23456789")
        return String((0..<count).compactMap { _ in chars.randomElement() })
    }
}
