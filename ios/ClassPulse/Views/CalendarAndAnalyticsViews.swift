import SwiftUI
import Charts

struct EvaluationsCalendarView: View {
    @Environment(ClassPulseStore.self) private var store
    @State private var selectedDate = Date()
    @State private var showCreateEvaluationSheet = false
    @State private var selectedEvaluation: Evaluation?

    private var role: UserRole { store.profile?.roleEnum ?? .student }
    private var currentUid: String { store.authService.currentUser?.uid ?? "" }

    private var selectedDayEvaluations: [Evaluation] {
        store.evaluations.filter {
            Calendar.current.isDate($0.scheduledDate, inSameDayAs: selectedDate)
        }
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                DatePicker(
                    "Evaluation Date",
                    selection: $selectedDate,
                    displayedComponents: [.date]
                )
                .datePickerStyle(.graphical)
                .tint(ClassPulseColors.primary)
                .classPulseCard()

                Text("Evaluations on \(selectedDate.formatted(date: .abbreviated, time: .omitted))")
                    .font(.headline)
                    .foregroundStyle(ClassPulseColors.textPrimary)

                if selectedDayEvaluations.isEmpty {
                    ContentUnavailableView(
                        "No Evaluations Scheduled",
                        systemImage: "calendar.badge.checkmark",
                        description: Text("Select another date or review all upcoming exams and projects below.")
                    )
                    .classPulseCard()
                } else {
                    ForEach(selectedDayEvaluations) { eval in
                        EvaluationCardRow(
                            evaluation: eval,
                            isExternalSubject: role == .teacher && eval.teacherId != currentUid
                        ) {
                            selectedEvaluation = eval
                        }
                    }
                }

                if !store.evaluations.isEmpty {
                    Text("All Upcoming Schedule")
                        .font(.headline)
                        .foregroundStyle(ClassPulseColors.textPrimary)
                        .padding(.top, 8)

                    ForEach(store.evaluations) { eval in
                        EvaluationCardRow(
                            evaluation: eval,
                            isExternalSubject: role == .teacher && eval.teacherId != currentUid
                        ) {
                            selectedEvaluation = eval
                        }
                    }
                }
            }
            .padding(16)
        }
        .background(ClassPulseColors.background)
        .navigationTitle("Calendar")
        .toolbar {
            if role == .teacher && !store.classrooms.isEmpty {
                ToolbarItem(placement: .topBarLeading) {
                    Button { showCreateEvaluationSheet = true } label: {
                        Label("Schedule", systemImage: "plus")
                    }
                }
            }
        }
        .sheet(isPresented: $showCreateEvaluationSheet) {
            CreateEvaluationSheet()
        }
        .sheet(item: $selectedEvaluation) { eval in
            EvaluationDetailSheet(evaluation: eval)
        }
    }
}

private struct EvaluationCardRow: View {
    let evaluation: Evaluation
    let isExternalSubject: Bool
    let onTap: () -> Void

    var body: some View {
        Button(action: onTap) {
            VStack(alignment: .leading, spacing: 8) {
                HStack(spacing: 8) {
                    Text(evaluation.typeEnum.label)
                        .font(.caption.weight(.bold))
                        .padding(.horizontal, 8)
                        .padding(.vertical, 4)
                        .background(evaluation.typeEnum.isSharedAcrossSubjects
                            ? ClassPulseColors.tertiaryContainer
                            : ClassPulseColors.primaryContainer)
                        .foregroundStyle(evaluation.typeEnum.isSharedAcrossSubjects
                            ? ClassPulseColors.tertiary
                            : ClassPulseColors.primary)
                        .clipShape(Capsule())

                    if isExternalSubject {
                        Text("Cohort • Other Subject")
                            .font(.caption.weight(.semibold))
                            .padding(.horizontal, 8)
                            .padding(.vertical, 4)
                            .background(ClassPulseColors.secondaryContainer)
                            .foregroundStyle(ClassPulseColors.statusCohort)
                            .clipShape(Capsule())
                    }

                    Spacer()

                    Text(evaluation.scheduledDate, style: .date)
                        .font(.caption)
                        .foregroundStyle(ClassPulseColors.textSecondary)
                }

                Text(evaluation.title)
                    .font(.headline)
                    .foregroundStyle(ClassPulseColors.textPrimary)

                Text("\(evaluation.subject) • \(evaluation.teacherName) • \(evaluation.durationMinutes) min")
                    .font(.caption)
                    .foregroundStyle(ClassPulseColors.textSecondary)

                if evaluation.hasExamSample {
                    Label("Exam Sample Included", systemImage: "doc.text.magnifyingglass")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(ClassPulseColors.secondary)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .classPulseCard()
        }
        .buttonStyle(.plain)
    }
}

private struct EvaluationDetailSheet: View {
    @Environment(\.dismiss) private var dismiss
    let evaluation: Evaluation

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    VStack(alignment: .leading, spacing: 6) {
                        Text(evaluation.typeEnum.label.uppercased())
                            .font(.caption.weight(.bold))
                            .foregroundStyle(ClassPulseColors.tertiary)
                        Text(evaluation.title)
                            .font(.title2.weight(.bold))
                            .foregroundStyle(ClassPulseColors.textPrimary)
                        Text("\(evaluation.subject) • \(evaluation.classroomName)")
                            .font(.subheadline)
                            .foregroundStyle(ClassPulseColors.secondary)
                        Text("Scheduled: \(evaluation.scheduledDate.formatted(date: .long, time: .shortened)) (\(evaluation.durationMinutes) min)")
                            .font(.caption)
                            .foregroundStyle(ClassPulseColors.textSecondary)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .classPulseCard()

                    if !evaluation.notes.isEmpty {
                        VStack(alignment: .leading, spacing: 6) {
                            Text("Preparation Notes")
                                .font(.headline)
                            Text(evaluation.notes)
                                .font(.body)
                                .foregroundStyle(ClassPulseColors.textSecondary)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .classPulseCard()
                    }

                    if evaluation.hasExamSample {
                        VStack(alignment: .leading, spacing: 10) {
                            Label("Exam Sample & Study Guide", systemImage: "doc.text.magnifyingglass")
                                .font(.headline)
                                .foregroundStyle(ClassPulseColors.primary)

                            if let sampleText = evaluation.examSampleText, !sampleText.isEmpty {
                                Text(sampleText)
                                    .font(.body)
                                    .foregroundStyle(ClassPulseColors.textPrimary)
                            }

                            ForEach(evaluation.sampleAttachmentItems) { item in
                                if let url = item.url, item.isWebLink {
                                    Link(destination: url) {
                                        Label(item.title, systemImage: "link")
                                            .font(.subheadline.weight(.medium))
                                    }
                                } else {
                                    Label(item.title, systemImage: "paperclip")
                                        .font(.subheadline)
                                }
                            }
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .classPulseCard()
                    }
                }
                .padding(16)
            }
            .background(ClassPulseColors.background)
            .navigationTitle("Evaluation")
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                }
            }
        }
    }
}

struct CreateEvaluationSheet: View {
    @Environment(ClassPulseStore.self) private var store
    @Environment(\.dismiss) private var dismiss

    @State private var selectedClassroomId = ""
    @State private var title = ""
    @State private var evaluationType: EvaluationType = .exam
    @State private var notes = ""
    @State private var examSampleText = ""
    @State private var sampleLabel = ""
    @State private var sampleURL = ""
    @State private var sampleAttachments: [String] = []
    @State private var scheduledDate = Date().addingTimeInterval(72 * 3600)
    @State private var durationMinutes: Int64 = 60

    var body: some View {
        NavigationStack {
            Form {
                Picker("Classroom", selection: $selectedClassroomId) {
                    ForEach(store.classrooms) { room in
                        Text("\(room.name) (\(room.subject))").tag(room.resolvedId)
                    }
                }
                Picker("Type", selection: $evaluationType) {
                    ForEach(EvaluationType.allCases) { type in
                        Text(type.label).tag(type)
                    }
                }
                TextField("Title (e.g. Midterm Exam)", text: $title)
                DatePicker("Date & Time", selection: $scheduledDate)
                Stepper("Duration: \(durationMinutes) min", value: $durationMinutes, in: 10...240, step: 5)
                TextField("Topics & Notes", text: $notes, axis: .vertical)
                    .lineLimit(2...4)

                Section("Exam Sample (Optional)") {
                    TextField("Sample questions or format", text: $examSampleText, axis: .vertical)
                        .lineLimit(3...6)
                    HStack {
                        TextField("Label", text: $sampleLabel)
                        TextField("https://...", text: $sampleURL)
                            .keyboardType(.URL)
                            .textInputAutocapitalization(.never)
                        Button("Add") {
                            let clean = sampleURL.trimmingCharacters(in: .whitespacesAndNewlines)
                            guard !clean.isEmpty else { return }
                            sampleAttachments.append(AttachmentCodec.encode(title: sampleLabel, uri: clean))
                            sampleLabel = ""
                            sampleURL = ""
                        }
                    }
                    ForEach(AttachmentCodec.decodeList(sampleAttachments)) { item in
                        Text(item.title).font(.caption)
                    }
                }
            }
            .navigationTitle("Schedule Evaluation")
            .onAppear {
                if selectedClassroomId.isEmpty {
                    selectedClassroomId = store.classrooms.first?.resolvedId ?? ""
                }
            }
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        guard let room = store.classrooms.first(where: { $0.resolvedId == selectedClassroomId }) else { return }
                        Task {
                            if await store.createEvaluation(
                                classroom: room,
                                title: title,
                                type: evaluationType,
                                notes: notes,
                                examSampleText: examSampleText,
                                examSampleAttachments: sampleAttachments,
                                scheduledDate: scheduledDate,
                                durationMinutes: durationMinutes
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

struct TeacherAnalyticsView: View {
    @Environment(ClassPulseStore.self) private var store

    private struct SubjectLoad: Identifiable {
        var id: String { subject }
        let subject: String
        let homeworkCount: Int
        let evalCount: Int
    }

    private var subjectLoads: [SubjectLoad] {
        var bySubject: [String: (hw: Int, ev: Int)] = [:]
        for hw in store.assignments {
            let current = bySubject[hw.subject] ?? (0, 0)
            bySubject[hw.subject] = (current.hw + 1, current.ev)
        }
        for ev in store.evaluations where ev.teacherId == store.authService.currentUser?.uid {
            let current = bySubject[ev.subject] ?? (0, 0)
            bySubject[ev.subject] = (current.hw, current.ev + 1)
        }
        return bySubject.map { SubjectLoad(subject: $0.key, homeworkCount: $0.value.hw, evalCount: $0.value.ev) }
            .sorted { $0.subject < $1.subject }
    }

    var body: some View {
        let withAttachments = store.assignments.filter { !$0.attachments.isEmpty }.count
        let withExamSamples = store.evaluations.filter { $0.hasExamSample }.count

        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                Text("Workload & Resources Overview")
                    .font(.headline)
                    .foregroundStyle(ClassPulseColors.textPrimary)

                Text("Student homework finished ticks remain strictly private between students and parents.")
                    .font(.caption)
                    .foregroundStyle(ClassPulseColors.textSecondary)

                HStack(spacing: 12) {
                    VStack(alignment: .leading, spacing: 4) {
                        Text("\(withAttachments)/\(store.assignments.count)")
                            .font(.title2.weight(.bold))
                            .foregroundStyle(ClassPulseColors.primary)
                        Text("Homework w/ Resources")
                            .font(.caption)
                            .foregroundStyle(ClassPulseColors.textSecondary)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .classPulseCard()

                    VStack(alignment: .leading, spacing: 4) {
                        Text("\(withExamSamples)/\(store.evaluations.count)")
                            .font(.title2.weight(.bold))
                            .foregroundStyle(ClassPulseColors.secondary)
                        Text("Evals w/ Exam Samples")
                            .font(.caption)
                            .foregroundStyle(ClassPulseColors.textSecondary)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .classPulseCard()
                }

                if !subjectLoads.isEmpty {
                    VStack(alignment: .leading, spacing: 10) {
                        Text("Assignments & Evaluations by Subject")
                            .font(.subheadline.weight(.semibold))

                        Chart(subjectLoads) { item in
                            BarMark(
                                x: .value("Subject", item.subject),
                                y: .value("Homework", item.homeworkCount)
                            )
                            .foregroundStyle(ClassPulseColors.primary)

                            BarMark(
                                x: .value("Subject", item.subject),
                                y: .value("Evaluations", item.evalCount)
                            )
                            .foregroundStyle(ClassPulseColors.tertiary)
                        }
                        .frame(height: 220)
                    }
                    .classPulseCard()
                }
            }
            .padding(16)
        }
        .background(ClassPulseColors.background)
        .navigationTitle("Analytics")
    }
}
