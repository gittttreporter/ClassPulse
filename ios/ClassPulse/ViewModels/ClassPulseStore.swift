import Foundation
import SwiftUI

enum MainTab: String, CaseIterable, Identifiable {
    case dashboard
    case homework
    case calendar
    case analytics

    var id: String { rawValue }

    var label: String {
        switch self {
        case .dashboard: return "Dashboard"
        case .homework: return "Homework"
        case .calendar: return "Calendar"
        case .analytics: return "Analytics"
        }
    }

    var systemImage: String {
        switch self {
        case .dashboard: return "square.grid.2x2.fill"
        case .homework: return "checklist"
        case .calendar: return "calendar"
        case .analytics: return "chart.bar.xaxis"
        }
    }
}

@MainActor
@Observable
final class ClassPulseStore {
    let authService: AuthService
    let networkMonitor: NetworkMonitor
    private let service: ClassPulseService
    private let notificationScheduler: NotificationScheduler

    private(set) var profile: UserProfile?
    private(set) var isLoadingProfile: Bool = false
    private(set) var classrooms: [Classroom] = []
    private(set) var assignments: [Assignment] = []
    private(set) var evaluations: [Evaluation] = []
    private(set) var progressByAssignmentId: [String: HomeworkProgress] = [:]
    private(set) var parentLinks: [ParentLink] = []

    var selectedTab: MainTab = .dashboard
    var selectedClassroomFilterId: String? = nil
    var searchText: String = ""
    var statusMessage: String?
    var errorMessage: String?
    var isMutating: Bool = false

    private var profileTask: Task<Void, Never>?
    private var roleDataTasks: [Task<Void, Never>] = []
    private var observedUid: String?
    private var observedRoleKey: String?

    init(
        authService: AuthService = AuthService(),
        networkMonitor: NetworkMonitor = NetworkMonitor(),
        service: ClassPulseService = ClassPulseService(),
        notificationScheduler: NotificationScheduler = NotificationScheduler()
    ) {
        self.authService = authService
        self.networkMonitor = networkMonitor
        self.service = service
        self.notificationScheduler = notificationScheduler
    }

    func bindSessionIfNeeded() {
        let uid = authService.currentUser?.uid
        guard uid != observedUid else { return }
        observedUid = uid
        cancelAllListeners()

        guard let uid else {
            profile = nil
            isLoadingProfile = false
            return
        }

        isLoadingProfile = true
        profileTask = Task {
            do {
                for try await loaded in service.streamUserProfile(uid: uid) {
                    if Task.isCancelled { break }
                    self.profile = loaded
                    self.isLoadingProfile = false
                    if let loaded {
                        self.startRoleListenersIfNeeded(uid: uid, role: loaded.roleEnum)
                    } else {
                        self.stopRoleListeners()
                    }
                }
            } catch {
                self.isLoadingProfile = false
                self.errorMessage = error.localizedDescription
            }
        }
    }

    private func startRoleListenersIfNeeded(uid: String, role: UserRole) {
        let roleKey = "\(uid)_\(role.rawValue)"
        guard observedRoleKey != roleKey else { return }
        stopRoleListeners()
        observedRoleKey = roleKey

        roleDataTasks.append(Task {
            do {
                for try await items in service.streamClassrooms(uid: uid, role: role) {
                    if Task.isCancelled { break }
                    self.classrooms = items
                }
            } catch {
                self.errorMessage = error.localizedDescription
            }
        })

        roleDataTasks.append(Task {
            do {
                for try await items in service.streamAssignments(uid: uid, role: role) {
                    if Task.isCancelled { break }
                    self.assignments = items
                    await self.refreshDeadlines()
                }
            } catch {
                self.errorMessage = error.localizedDescription
            }
        })

        roleDataTasks.append(Task {
            do {
                for try await items in service.streamEvaluations(uid: uid, role: role) {
                    if Task.isCancelled { break }
                    self.evaluations = items
                    await self.refreshDeadlines()
                }
            } catch {
                self.errorMessage = error.localizedDescription
            }
        })

        roleDataTasks.append(Task {
            do {
                for try await items in service.streamHomeworkProgress(uid: uid, role: role) {
                    if Task.isCancelled { break }
                    var map: [String: HomeworkProgress] = [:]
                    for entry in items {
                        map[entry.assignmentId] = entry
                    }
                    self.progressByAssignmentId = map
                    await self.refreshDeadlines()
                }
            } catch {
                self.errorMessage = error.localizedDescription
            }
        })

        if role != .teacher {
            roleDataTasks.append(Task {
                do {
                    for try await links in service.streamParentLinks(uid: uid, role: role) {
                        if Task.isCancelled { break }
                        self.parentLinks = links
                    }
                } catch {
                    self.errorMessage = error.localizedDescription
                }
            })
        }
    }

    private func stopRoleListeners() {
        roleDataTasks.forEach { $0.cancel() }
        roleDataTasks.removeAll()
        observedRoleKey = nil
        classrooms = []
        assignments = []
        evaluations = []
        progressByAssignmentId = [:]
        parentLinks = []
    }

    private func cancelAllListeners() {
        profileTask?.cancel()
        profileTask = nil
        stopRoleListeners()
    }

    private func refreshDeadlines() async {
        guard profile?.roleEnum != .teacher else { return }
        let doneIds = Set(progressByAssignmentId.values.filter(\.completed).map(\.assignmentId))
        await notificationScheduler.rescheduleDeadlines(
            assignments: assignments,
            evaluations: evaluations,
            completedAssignmentIds: doneIds
        )
    }

    // MARK: - Derived Filtering

    var availableTabs: [MainTab] {
        profile?.roleEnum == .teacher
            ? [.dashboard, .homework, .calendar, .analytics]
            : [.dashboard, .homework, .calendar]
    }

    var filteredAssignments: [Assignment] {
        assignments.filter { item in
            let matchesClass = selectedClassroomFilterId == nil || item.classroomId == selectedClassroomFilterId
            let q = searchText.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
            let matchesSearch = q.isEmpty ||
                item.title.lowercased().contains(q) ||
                item.subject.lowercased().contains(q) ||
                item.description.lowercased().contains(q)
            return matchesClass && matchesSearch
        }
    }

    // MARK: - Actions

    func completeOnboarding(role: UserRole, displayName: String) async {
        isMutating = true
        defer { isMutating = false }
        do {
            let email = authService.currentUser?.email ?? ""
            profile = try await service.createUserProfile(role: role, displayName: displayName, email: email)
            statusMessage = "Welcome to ClassPulse as \(role.label)!"
        } catch {
            errorMessage = error.localizedDescription
        }
    }

    func createClassroom(name: String, subject: String, section: String, cohortGroup: String) async -> Bool {
        guard let profile else { return false }
        isMutating = true
        defer { isMutating = false }
        do {
            try await service.createClassroom(
                name: name,
                subject: subject,
                section: section,
                cohortGroup: cohortGroup,
                teacherName: profile.displayName
            )
            statusMessage = "Class created and join code generated."
            return true
        } catch {
            errorMessage = error.localizedDescription
            return false
        }
    }

    func joinClassroom(code: String) async -> Bool {
        guard let profile else { return false }
        isMutating = true
        defer { isMutating = false }
        do {
            try await service.joinClassroomByCode(
                rawCode: code,
                studentName: profile.displayName,
                studentCode: profile.studentCode,
                linkedParentIds: parentLinks.map(\.parentId)
            )
            statusMessage = "Enrolled in classroom."
            return true
        } catch {
            errorMessage = error.localizedDescription
            return false
        }
    }

    func linkChild(code: String) async -> Bool {
        isMutating = true
        defer { isMutating = false }
        do {
            try await service.linkStudentByCode(rawCode: code)
            statusMessage = "Linked student profile."
            return true
        } catch {
            errorMessage = error.localizedDescription
            return false
        }
    }

    func createAssignment(
        classroom: Classroom,
        title: String,
        description: String,
        attachments: [String],
        dueDate: Date
    ) async -> Bool {
        guard let profile else { return false }
        isMutating = true
        defer { isMutating = false }
        do {
            try await service.createAssignment(
                classroom: classroom,
                teacherName: profile.displayName,
                title: title,
                description: description,
                attachments: attachments,
                dueDate: dueDate
            )
            statusMessage = "Homework assigned."
            return true
        } catch {
            errorMessage = error.localizedDescription
            return false
        }
    }

    func createEvaluation(
        classroom: Classroom,
        title: String,
        type: EvaluationType,
        notes: String,
        examSampleText: String,
        examSampleAttachments: [String],
        scheduledDate: Date,
        durationMinutes: Int64
    ) async -> Bool {
        guard let profile else { return false }
        isMutating = true
        defer { isMutating = false }
        do {
            try await service.createEvaluation(
                classroom: classroom,
                teacherName: profile.displayName,
                title: title,
                type: type,
                notes: notes,
                examSampleText: examSampleText,
                examSampleAttachments: examSampleAttachments,
                scheduledDate: scheduledDate,
                durationMinutes: durationMinutes
            )
            statusMessage = "Evaluation added to calendar."
            return true
        } catch {
            errorMessage = error.localizedDescription
            return false
        }
    }

    func toggleFinished(assignment: Assignment) async {
        guard let profile, profile.roleEnum == .student else { return }
        let current = progressByAssignmentId[assignment.resolvedId]?.completed ?? false
        let next = !current
        do {
            try await service.toggleHomeworkFinished(
                assignment: assignment,
                studentName: profile.displayName,
                studentCode: profile.studentCode,
                linkedParentIds: parentLinks.map(\.parentId),
                completed: next
            )
        } catch {
            errorMessage = error.localizedDescription
        }
    }
}
