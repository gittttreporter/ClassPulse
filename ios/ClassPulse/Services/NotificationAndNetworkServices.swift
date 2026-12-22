import Foundation
import Network
import UserNotifications

@MainActor
@Observable
final class NetworkMonitor {
    private(set) var isOnline: Bool = true
    private let monitor = NWPathMonitor()
    private let queue = DispatchQueue(label: "com.classpulse.networkmonitor")

    init() {
        monitor.pathUpdateHandler = { [weak self] path in
            let online = path.status == .satisfied
            Task { @MainActor in
                self?.isOnline = online
            }
        }
        monitor.start(queue: queue)
    }

    deinit {
        monitor.cancel()
    }
}

final class NotificationScheduler {
    private let center = UNUserNotificationCenter.current()

    func requestAuthorizationIfNeeded() async -> Bool {
        let settings = await center.notificationSettings()
        switch settings.authorizationStatus {
        case .authorized, .provisional, .ephemeral:
            return true
        case .notDetermined:
            return (try? await center.requestAuthorization(options: [.alert, .badge, .sound])) ?? false
        default:
            return false
        }
    }

    func rescheduleDeadlines(
        assignments: [Assignment],
        evaluations: [Evaluation],
        completedAssignmentIds: Set<String>
    ) async {
        let authorized = await requestAuthorizationIfNeeded()
        guard authorized else { return }

        center.removeAllPendingNotificationRequests()

        let now = Date()
        for assignment in assignments where !completedAssignmentIds.contains(assignment.resolvedId) {
            scheduleReminders(
                idPrefix: "asg_\(assignment.resolvedId)",
                title: "\(assignment.subject): \(assignment.title)",
                bodyPrefix: "Homework due",
                targetDate: assignment.dueDate,
                now: now
            )
        }

        for evaluation in evaluations {
            scheduleReminders(
                idPrefix: "eval_\(evaluation.resolvedId)",
                title: "\(evaluation.typeEnum.label) • \(evaluation.subject)",
                bodyPrefix: "\(evaluation.title) scheduled",
                targetDate: evaluation.scheduledDate,
                now: now
            )
        }
    }

    private func scheduleReminders(
        idPrefix: String,
        title: String,
        bodyPrefix: String,
        targetDate: Date,
        now: Date
    ) {
        let offsets: [(suffix: String, interval: TimeInterval, text: String)] = [
            ("24h", -24 * 3600, "\(bodyPrefix) in 24 hours"),
            ("2h", -2 * 3600, "\(bodyPrefix) in 2 hours")
        ]

        for offset in offsets {
            let fireDate = targetDate.addingTimeInterval(offset.interval)
            guard fireDate > now else { continue }
            let components = Calendar.current.dateComponents([.year, .month, .day, .hour, .minute], from: fireDate)
            let trigger = UNCalendarNotificationTrigger(dateMatching: components, repeats: false)
            let content = UNMutableNotificationContent()
            content.title = title
            content.body = offset.text
            content.sound = .default

            let request = UNNotificationRequest(
                identifier: "\(idPrefix)_\(offset.suffix)",
                content: content,
                trigger: trigger
            )
            center.add(request)
        }
    }
}
