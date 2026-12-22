import Foundation
import FirebaseFirestore

enum UserRole: String, CaseIterable, Codable, Identifiable {
    case teacher
    case student
    case parent

    var id: String { rawValue }

    var label: String {
        switch self {
        case .teacher: return "Teacher"
        case .student: return "Student"
        case .parent: return "Parent"
        }
    }

    var subtitle: String {
        switch self {
        case .teacher: return "Create classes, attach homework resources, share exam samples, and view cohort calendars."
        case .student: return "Join classes, open homework attachments, privately mark finished, and check exam samples."
        case .parent: return "Link with your child's code to follow homework completion and upcoming evaluations."
        }
    }

    var systemImage: String {
        switch self {
        case .teacher: return "person.crop.rectangle.stack.fill"
        case .student: return "graduationcap.fill"
        case .parent: return "figure.2.and.child.holdinghands"
        }
    }
}

enum EvaluationType: String, CaseIterable, Codable, Identifiable {
    case quiz
    case exam
    case project
    case lab
    case presentation

    var id: String { rawValue }

    var label: String {
        switch self {
        case .quiz: return "Quiz"
        case .exam: return "Exam"
        case .project: return "Project"
        case .lab: return "Lab"
        case .presentation: return "Presentation"
        }
    }

    var isSharedAcrossSubjects: Bool {
        self == .exam || self == .project
    }
}

struct AttachmentItem: Identifiable, Hashable {
    var id: String { raw }
    let title: String
    let uri: String
    let raw: String

    var isWebLink: Bool {
        let lower = uri.lowercased()
        return lower.hasPrefix("http://") || lower.hasPrefix("https://")
    }

    var url: URL? {
        URL(string: uri)
    }
}

enum AttachmentCodec {
    static func encode(title: String, uri: String) -> String {
        let cleanUri = String(uri.trimmingCharacters(in: .whitespacesAndNewlines).prefix(420))
        let sanitizedTitle = title
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .replacingOccurrences(of: "|", with: " ")
        let fallbackName = cleanUri.split(separator: "/").last
            .map { String($0).split(separator: "?").first.map(String.init) ?? "Attachment" }
            ?? "Attachment"
        let cleanTitle = String((sanitizedTitle.isEmpty ? fallbackName : sanitizedTitle).prefix(75))
        return "\(cleanTitle)|\(cleanUri)"
    }

    static func decode(_ raw: String) -> AttachmentItem {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        if let sepIndex = trimmed.firstIndex(of: "|"),
           sepIndex > trimmed.startIndex,
           trimmed.index(after: sepIndex) < trimmed.endIndex {
            let titlePart = String(trimmed[..<sepIndex]).trimmingCharacters(in: .whitespacesAndNewlines)
            let uriPart = String(trimmed[trimmed.index(after: sepIndex)...]).trimmingCharacters(in: .whitespacesAndNewlines)
            return AttachmentItem(
                title: titlePart.isEmpty ? "Attachment" : titlePart,
                uri: uriPart,
                raw: trimmed
            )
        } else {
            let fallbackName = trimmed.split(separator: "/").last
                .map { String($0).split(separator: "?").first.map(String.init) ?? "Attachment" }
                ?? "Attachment"
            return AttachmentItem(
                title: fallbackName.isEmpty ? "Attachment" : fallbackName,
                uri: trimmed,
                raw: trimmed
            )
        }
    }

    static func decodeList(_ rawList: [String]) -> [AttachmentItem] {
        rawList
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }
            .map(decode)
    }
}

enum CohortNormalizer {
    static func normalize(_ rawGroup: String) -> String {
        let upper = rawGroup.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        let replaced = upper.replacingOccurrences(
            of: "[^A-Z0-9]+",
            with: "_",
            options: .regularExpression
        )
        let trimmed = replaced.trimmingCharacters(in: CharacterSet(charactersIn: "_"))
        return String(trimmed.prefix(40))
    }
}

struct UserProfile: Identifiable, Codable, Hashable {
    @DocumentID var id: String?
    var userId: String = ""
    var displayName: String = ""
    var email: String = ""
    var role: String = UserRole.student.rawValue
    var studentCode: String?
    var linkedStudentIds: [String] = []
    var linkedParentIds: [String] = []
    @ServerTimestamp var createdAt: Timestamp?
    @ServerTimestamp var updatedAt: Timestamp?

    var roleEnum: UserRole {
        UserRole(rawValue: role.lowercased()) ?? .student
    }
}

struct Cohort: Identifiable, Codable, Hashable {
    @DocumentID var id: String?
    var cohortKey: String = ""
    var displayName: String = ""
    var teacherUids: [String] = []
    var examProjectEvalIds: [String] = []
    @ServerTimestamp var createdAt: Timestamp?
    @ServerTimestamp var updatedAt: Timestamp?
}

struct Classroom: Identifiable, Codable, Hashable {
    @DocumentID var id: String?
    var name: String = ""
    var subject: String = ""
    var section: String?
    var cohortGroup: String?
    var cohortKey: String?
    var classCode: String = ""
    var teacherId: String = ""
    var teacherName: String = ""
    var studentUids: [String] = []
    var parentUids: [String] = []
    var assignmentIds: [String] = []
    var evaluationIds: [String] = []
    @ServerTimestamp var createdAt: Timestamp?
    @ServerTimestamp var updatedAt: Timestamp?

    var resolvedId: String { id ?? "" }
    var resolvedCohortKey: String {
        if let key = cohortKey, !key.isEmpty { return key }
        return CohortNormalizer.normalize(cohortGroup ?? "")
    }
}

struct Enrollment: Identifiable, Codable, Hashable {
    @DocumentID var id: String?
    var classroomId: String = ""
    var classroomName: String = ""
    var subject: String = ""
    var classCode: String = ""
    var teacherId: String = ""
    var teacherName: String = ""
    var studentId: String = ""
    var studentName: String = ""
    var parentUids: [String] = []
    @ServerTimestamp var createdAt: Timestamp?
    @ServerTimestamp var updatedAt: Timestamp?
}

struct Assignment: Identifiable, Codable, Hashable {
    @DocumentID var id: String?
    var classroomId: String = ""
    var classroomName: String = ""
    var subject: String = ""
    var teacherId: String = ""
    var teacherName: String = ""
    var title: String = ""
    var description: String = ""
    var attachments: [String] = []
    var dueDateMillis: Int64 = 0
    var studentUids: [String] = []
    var parentUids: [String] = []
    @ServerTimestamp var createdAt: Timestamp?
    @ServerTimestamp var updatedAt: Timestamp?

    var resolvedId: String { id ?? "" }
    var dueDate: Date { Date(timeIntervalSince1970: TimeInterval(dueDateMillis) / 1000.0) }
    var attachmentItems: [AttachmentItem] { AttachmentCodec.decodeList(attachments) }
}

struct Evaluation: Identifiable, Codable, Hashable {
    @DocumentID var id: String?
    var classroomId: String = ""
    var classroomName: String = ""
    var subject: String = ""
    var teacherId: String = ""
    var teacherName: String = ""
    var cohortKey: String?
    var title: String = ""
    var evaluationType: String = EvaluationType.quiz.rawValue
    var notes: String = ""
    var examSampleText: String?
    var examSampleAttachments: [String] = []
    var scheduledDateMillis: Int64 = 0
    var durationMinutes: Int64 = 45
    var studentUids: [String] = []
    var parentUids: [String] = []
    var examProjectTeacherUids: [String] = []
    @ServerTimestamp var createdAt: Timestamp?
    @ServerTimestamp var updatedAt: Timestamp?

    var resolvedId: String { id ?? "" }
    var scheduledDate: Date { Date(timeIntervalSince1970: TimeInterval(scheduledDateMillis) / 1000.0) }
    var typeEnum: EvaluationType { EvaluationType(rawValue: evaluationType.lowercased()) ?? .quiz }
    var sampleAttachmentItems: [AttachmentItem] { AttachmentCodec.decodeList(examSampleAttachments) }
    var hasExamSample: Bool {
        !(examSampleText ?? "").trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || !examSampleAttachments.isEmpty
    }
}

struct HomeworkProgress: Identifiable, Codable, Hashable {
    @DocumentID var id: String?
    var assignmentId: String = ""
    var classroomId: String = ""
    var studentId: String = ""
    var studentName: String = ""
    var parentUids: [String] = []
    var completed: Bool = false
    var completedAtMillis: Int64 = 0
    @ServerTimestamp var updatedAt: Timestamp?
}

struct ParentLink: Identifiable, Codable, Hashable {
    @DocumentID var id: String?
    var parentId: String = ""
    var studentId: String = ""
    var studentName: String = ""
    var code: String = ""
    @ServerTimestamp var createdAt: Timestamp?
}
