import SwiftUI

struct DashboardView: View {
    @Environment(ClassPulseStore.self) private var store
    @State private var showCreateClassSheet = false
    @State private var showJoinClassSheet = false
    @State private var showLinkStudentSheet = false
    @State private var showCreateHomeworkSheet = false

    private var role: UserRole {
        store.profile?.roleEnum ?? .student
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                headerBanner
                summaryMetrics
                if role == .student, let code = store.profile?.studentCode {
                    studentCodeCard(code: code)
                }
                quickActionsRow
                classroomsSection
            }
            .padding(16)
        }
        .background(ClassPulseColors.background)
        .navigationTitle("ClassPulse")
        .sheet(isPresented: $showCreateClassSheet) {
            CreateClassroomSheet()
        }
        .sheet(isPresented: $showJoinClassSheet) {
            JoinClassroomSheet()
        }
        .sheet(isPresented: $showLinkStudentSheet) {
            LinkStudentSheet()
        }
        .sheet(isPresented: $showCreateHomeworkSheet) {
            CreateHomeworkSheet()
        }
    }

    private var headerBanner: some View {
        HStack {
            VStack(alignment: .leading, spacing: 4) {
                Text("Welcome back, \(store.profile?.displayName ?? "")")
                    .font(.title2.weight(.bold))
                    .foregroundStyle(ClassPulseColors.textPrimary)
                Text("\(role.label) Workspace")
                    .font(.subheadline.weight(.medium))
                    .foregroundStyle(ClassPulseColors.secondary)
            }
            Spacer()
        }
        .classPulseCard()
    }

    private var summaryMetrics: some View {
        let finishedCount = store.assignments.filter {
            store.progressByAssignmentId[$0.resolvedId]?.completed == true
        }.count

        return HStack(spacing: 12) {
            MetricTile(
                title: "Classes",
                value: "\(store.classrooms.count)",
                tint: ClassPulseColors.primary
            )
            MetricTile(
                title: "Homework",
                value: "\(store.assignments.count)",
                tint: ClassPulseColors.secondary
            )
            if role == .teacher {
                MetricTile(
                    title: "Calendar",
                    value: "\(store.evaluations.count)",
                    tint: ClassPulseColors.tertiary
                )
            } else {
                MetricTile(
                    title: "Finished",
                    value: "\(finishedCount)",
                    tint: ClassPulseColors.statusFinished
                )
            }
        }
    }

    private func studentCodeCard(code: String) -> some View {
        HStack {
            VStack(alignment: .leading, spacing: 4) {
                Text("Parent Link Code")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(ClassPulseColors.textSecondary)
                Text(code)
                    .font(.system(.title3, design: .monospaced).weight(.bold))
                    .foregroundStyle(ClassPulseColors.primary)
            }
            Spacer()
            ShareLink(item: "Use code \(code) in ClassPulse to view my homework progress and calendar.") {
                Label("Share", systemImage: "square.and.arrow.up")
                    .font(.subheadline.weight(.semibold))
            }
            .buttonStyle(.borderedProminent)
            .tint(ClassPulseColors.primary)
        }
        .classPulseCard()
    }

    private var quickActionsRow: some View {
        HStack(spacing: 12) {
            switch role {
            case .teacher:
                Button { showCreateClassSheet = true } label: {
                    Label("New Class", systemImage: "plus.rectangle.on.folder")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(.borderedProminent)
                .tint(ClassPulseColors.primary)

                Button { showCreateHomeworkSheet = true } label: {
                    Label("Assign Work", systemImage: "doc.badge.plus")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(.bordered)
                .tint(ClassPulseColors.secondary)
                .disabled(store.classrooms.isEmpty)

            case .student:
                Button { showJoinClassSheet = true } label: {
                    Label("Join Class by Code", systemImage: "person.badge.plus")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(.borderedProminent)
                .tint(ClassPulseColors.primary)

            case .parent:
                Button { showLinkStudentSheet = true } label: {
                    Label("Link Child Code", systemImage: "link.badge.plus")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(.borderedProminent)
                .tint(ClassPulseColors.primary)
            }
        }
    }

    private var classroomsSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(role == .teacher ? "Your Classrooms" : "Enrolled Subjects")
                .font(.headline)
                .foregroundStyle(ClassPulseColors.textPrimary)

            if store.classrooms.isEmpty {
                ContentUnavailableView(
                    "No Classes Yet",
                    systemImage: "books.vertical",
                    description: Text(role == .teacher
                        ? "Create your first classroom to generate a student join code."
                        : "Join a classroom or link a student code to get started.")
                )
                .classPulseCard()
            } else {
                ForEach(store.classrooms) { classroom in
                    HStack {
                        VStack(alignment: .leading, spacing: 4) {
                            Text(classroom.name)
                                .font(.headline)
                                .foregroundStyle(ClassPulseColors.textPrimary)
                            Text(classroom.subject)
                                .font(.subheadline)
                                .foregroundStyle(ClassPulseColors.secondary)
                            if let cohort = classroom.cohortGroup, !cohort.isEmpty {
                                Text("Cohort: \(cohort)")
                                    .font(.caption)
                                    .foregroundStyle(ClassPulseColors.textSecondary)
                            }
                        }
                        Spacer()
                        Text(classroom.classCode)
                            .font(.system(.caption, design: .monospaced).weight(.bold))
                            .padding(.horizontal, 10)
                            .padding(.vertical, 6)
                            .background(ClassPulseColors.primaryContainer)
                            .foregroundStyle(ClassPulseColors.primary)
                            .clipShape(Capsule())
                    }
                    .classPulseCard()
                }
            }
        }
    }
}

private struct MetricTile: View {
    let title: String
    let value: String
    let tint: Color

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(value)
                .font(.system(size: 24, weight: .bold, design: .rounded))
                .foregroundStyle(tint)
            Text(title)
                .font(.caption.weight(.medium))
                .foregroundStyle(ClassPulseColors.textSecondary)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .classPulseCard()
    }
}

struct HomeworkFeedView: View {
    @Environment(ClassPulseStore.self) private var store
    @State private var showCreateHomeworkSheet = false

    private var role: UserRole {
        store.profile?.roleEnum ?? .student
    }

    var body: some View {
        @Bindable var bindableStore = store

        List {
            if store.filteredAssignments.isEmpty {
                ContentUnavailableView(
                    "No Homework Found",
                    systemImage: "checklist",
                    description: Text("Assigned homework and attached resources will appear here.")
                )
                .listRowBackground(Color.clear)
            } else {
                ForEach(store.filteredAssignments) { assignment in
                    HomeworkCardRow(assignment: assignment, role: role)
                        .listRowSeparator(.hidden)
                        .listRowBackground(Color.clear)
                }
            }
        }
        .listStyle(.plain)
        .background(ClassPulseColors.background)
        .searchable(text: $bindableStore.searchText, prompt: "Search homework or subjects")
        .navigationTitle("Homework")
        .toolbar {
            if role == .teacher && !store.classrooms.isEmpty {
                ToolbarItem(placement: .topBarLeading) {
                    Button { showCreateHomeworkSheet = true } label: {
                        Label("Assign", systemImage: "plus")
                    }
                }
            }
        }
        .sheet(isPresented: $showCreateHomeworkSheet) {
            CreateHomeworkSheet()
        }
    }
}

private struct HomeworkCardRow: View {
    @Environment(ClassPulseStore.self) private var store
    let assignment: Assignment
    let role: UserRole

    var body: some View {
        let progress = store.progressByAssignmentId[assignment.resolvedId]
        let isFinished = progress?.completed ?? false

        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text(assignment.subject)
                    .font(.caption.weight(.semibold))
                    .padding(.horizontal, 8)
                    .padding(.vertical, 4)
                    .background(ClassPulseColors.secondaryContainer)
                    .foregroundStyle(ClassPulseColors.secondary)
                    .clipShape(Capsule())

                Spacer()

                Text(assignment.dueDate, style: .date)
                    .font(.caption)
                    .foregroundStyle(ClassPulseColors.textSecondary)
            }

            Text(assignment.title)
                .font(.headline)
                .foregroundStyle(ClassPulseColors.textPrimary)

            if !assignment.description.isEmpty {
                Text(assignment.description)
                    .font(.subheadline)
                    .foregroundStyle(ClassPulseColors.textSecondary)
            }

            if !assignment.attachmentItems.isEmpty {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(assignment.attachmentItems) { item in
                            if let url = item.url, item.isWebLink {
                                Link(destination: url) {
                                    Label(item.title, systemImage: "link")
                                        .font(.caption.weight(.medium))
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 6)
                                        .background(ClassPulseColors.surfaceElevated)
                                        .clipShape(Capsule())
                                }
                            } else {
                                Label(item.title, systemImage: "paperclip")
                                    .font(.caption.weight(.medium))
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 6)
                                    .background(ClassPulseColors.surfaceElevated)
                                    .clipShape(Capsule())
                            }
                        }
                    }
                }
            }

            if role == .student {
                Button {
                    Task { await store.toggleFinished(assignment: assignment) }
                } label: {
                    Label(
                        isFinished ? "Marked Finished" : "Mark Finished",
                        systemImage: isFinished ? "checkmark.circle.fill" : "circle"
                    )
                    .font(.subheadline.weight(.semibold))
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 8)
                }
                .buttonStyle(.borderedProminent)
                .tint(isFinished ? ClassPulseColors.statusFinished : ClassPulseColors.primary)
            } else if role == .parent {
                Label(
                    isFinished ? "Finished by Student" : "Pending Completion",
                    systemImage: isFinished ? "checkmark.seal.fill" : "clock"
                )
                .font(.caption.weight(.semibold))
                .foregroundStyle(isFinished ? ClassPulseColors.statusFinished : ClassPulseColors.statusPending)
            }
        }
        .classPulseCard()
    }
}

// MARK: - Modal Sheets

struct CreateClassroomSheet: View {
    @Environment(ClassPulseStore.self) private var store
    @Environment(\.dismiss) private var dismiss

    @State private var name = ""
    @State private var subject = ""
    @State private var section = ""
    @State private var cohortGroup = ""

    var body: some View {
        NavigationStack {
            Form {
                TextField("Classroom Name (e.g. Math 101)", text: $name)
                TextField("Subject (e.g. Mathematics)", text: $subject)
                TextField("Section (Optional)", text: $section)
                TextField("Shared Class Cohort (e.g. Grade 10A)", text: $cohortGroup)
                Text("Teachers using the same cohort name automatically share Exam and Project dates.")
                    .font(.caption)
                    .foregroundStyle(ClassPulseColors.textSecondary)
            }
            .navigationTitle("New Classroom")
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Create") {
                        Task {
                            if await store.createClassroom(name: name, subject: subject, section: section, cohortGroup: cohortGroup) {
                                dismiss()
                            }
                        }
                    }
                    .disabled(name.trimmingCharacters(in: .whitespaces).isEmpty || subject.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
        }
    }
}

struct JoinClassroomSheet: View {
    @Environment(ClassPulseStore.self) private var store
    @Environment(\.dismiss) private var dismiss
    @State private var code = ""

    var body: some View {
        NavigationStack {
            Form {
                TextField("Class Join Code (e.g. MAT4X9K)", text: $code)
                    .textInputAutocapitalization(.characters)
                    .autocorrectionDisabled()
            }
            .navigationTitle("Join Class")
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Join") {
                        Task {
                            if await store.joinClassroom(code: code) { dismiss() }
                        }
                    }
                    .disabled(code.trimmingCharacters(in: .whitespaces).count < 4)
                }
            }
        }
    }
}

struct LinkStudentSheet: View {
    @Environment(ClassPulseStore.self) private var store
    @Environment(\.dismiss) private var dismiss
    @State private var code = ""

    var body: some View {
        NavigationStack {
            Form {
                TextField("Student Code (e.g. STU9K2M4)", text: $code)
                    .textInputAutocapitalization(.characters)
                    .autocorrectionDisabled()
            }
            .navigationTitle("Link Child Account")
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Link") {
                        Task {
                            if await store.linkChild(code: code) { dismiss() }
                        }
                    }
                    .disabled(code.trimmingCharacters(in: .whitespaces).count < 4)
                }
            }
        }
    }
}

struct CreateHomeworkSheet: View {
    @Environment(ClassPulseStore.self) private var store
    @Environment(\.dismiss) private var dismiss

    @State private var selectedClassroomId: String = ""
    @State private var title = ""
    @State private var description = ""
    @State private var dueDate = Date().addingTimeInterval(48 * 3600)
    @State private var attachmentTitle = ""
    @State private var attachmentURL = ""
    @State private var attachments: [String] = []
    @State private var showFileImporter = false

    var body: some View {
        NavigationStack {
            Form {
                Picker("Classroom", selection: $selectedClassroomId) {
                    ForEach(store.classrooms) { room in
                        Text("\(room.name) (\(room.subject))").tag(room.resolvedId)
                    }
                }
                TextField("Homework Title", text: $title)
                TextField("Instructions", text: $description, axis: .vertical)
                    .lineLimit(3...6)
                DatePicker("Due Date", selection: $dueDate)

                Section("Attachments (Up to 10)") {
                    HStack {
                        TextField("Label", text: $attachmentTitle)
                        TextField("https://...", text: $attachmentURL)
                            .keyboardType(.URL)
                            .autocorrectionDisabled()
                            .textInputAutocapitalization(.never)
                        Button("Add") {
                            let cleanURL = attachmentURL.trimmingCharacters(in: .whitespacesAndNewlines)
                            guard !cleanURL.isEmpty else { return }
                            attachments.append(AttachmentCodec.encode(title: attachmentTitle, uri: cleanURL))
                            attachmentTitle = ""
                            attachmentURL = ""
                        }
                    }

                    Button { showFileImporter = true } label: {
                        Label("Pick Document from Files", systemImage: "doc.badge.plus")
                    }

                    ForEach(AttachmentCodec.decodeList(attachments)) { item in
                        Text(item.title)
                            .font(.caption)
                    }
                }
            }
            .navigationTitle("Assign Homework")
            .onAppear {
                if selectedClassroomId.isEmpty {
                    selectedClassroomId = store.classrooms.first?.resolvedId ?? ""
                }
            }
            .fileImporter(isPresented: $showFileImporter, allowedContentTypes: [.item]) { result in
                if case .success(let url) = result {
                    attachments.append(AttachmentCodec.encode(title: url.lastPathComponent, uri: url.absoluteString))
                }
            }
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Assign") {
                        guard let room = store.classrooms.first(where: { $0.resolvedId == selectedClassroomId }) else { return }
                        Task {
                            if await store.createAssignment(
                                classroom: room,
                                title: title,
                                description: description,
                                attachments: attachments,
                                dueDate: dueDate
                            ) {
                                dismiss()
                            }
                        }
                    }
                    .disabled(title.trimmingCharacters(in: .whitespaces).isEmpty || selectedClassroomId.isEmpty)
                }
            }
        }
    }
}
