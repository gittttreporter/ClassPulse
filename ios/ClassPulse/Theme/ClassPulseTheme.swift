import SwiftUI
#if canImport(UIKit)
import UIKit
#endif

enum AppAppearanceMode: String, CaseIterable, Identifiable {
    case system
    case light
    case dark

    var id: String { rawValue }

    var label: String {
        switch self {
        case .system: return "System"
        case .light: return "Light"
        case .dark: return "Dark"
        }
    }

    var colorScheme: ColorScheme? {
        switch self {
        case .system: return nil
        case .light: return .light
        case .dark: return .dark
        }
    }
}

enum ClassPulseColors {
    // Nordic Academic (Light) & Obsidian Academic (Dark)
    static let primary = Color.adaptive(lightHex: 0x1E3A5F, darkHex: 0x93C5FD)
    static let onPrimary = Color.adaptive(lightHex: 0xFFFFFF, darkHex: 0x0B2545)
    static let primaryContainer = Color.adaptive(lightHex: 0xD6E4F7, darkHex: 0x1E3A5F)

    static let secondary = Color.adaptive(lightHex: 0x0D9488, darkHex: 0x2DD4BF)
    static let secondaryContainer = Color.adaptive(lightHex: 0xCCFBF1, darkHex: 0x134E4A)

    static let tertiary = Color.adaptive(lightHex: 0xEA580C, darkHex: 0xFB923C)
    static let tertiaryContainer = Color.adaptive(lightHex: 0xFFEDD5, darkHex: 0x7C2D12)

    static let background = Color.adaptive(lightHex: 0xF8FAFC, darkHex: 0x0B1120)
    static let surface = Color.adaptive(lightHex: 0xFFFFFF, darkHex: 0x111827)
    static let surfaceElevated = Color.adaptive(lightHex: 0xF1F5F9, darkHex: 0x1E293B)

    static let textPrimary = Color.adaptive(lightHex: 0x0F172A, darkHex: 0xF8FAFC)
    static let textSecondary = Color.adaptive(lightHex: 0x475569, darkHex: 0x94A3B8)
    static let outline = Color.adaptive(lightHex: 0xCBD5E1, darkHex: 0x293548)

    // Semantic Status Colors
    static let statusFinished = Color.adaptive(lightHex: 0x059669, darkHex: 0x34D399)
    static let statusPending = Color.adaptive(lightHex: 0xD97706, darkHex: 0xFBBF24)
    static let statusOverdue = Color.adaptive(lightHex: 0xDC2626, darkHex: 0xF87171)
    static let statusCohort = Color.adaptive(lightHex: 0x2563EB, darkHex: 0x60A5FA)
}

extension Color {
    static func adaptive(lightHex: UInt32, darkHex: UInt32) -> Color {
        #if canImport(UIKit)
        return Color(UIColor { traits in
            let hex = traits.userInterfaceStyle == .dark ? darkHex : lightHex
            return UIColor(
                red: CGFloat((hex >> 16) & 0xFF) / 255.0,
                green: CGFloat((hex >> 8) & 0xFF) / 255.0,
                blue: CGFloat(hex & 0xFF) / 255.0,
                alpha: 1.0
            )
        })
        #else
        return Color(
            red: Double((lightHex >> 16) & 0xFF) / 255.0,
            green: Double((lightHex >> 8) & 0xFF) / 255.0,
            blue: Double(lightHex & 0xFF) / 255.0
        )
        #endif
    }
}

struct ClassPulseCardModifier: ViewModifier {
    func body(content: Content) -> some View {
        content
            .padding(16)
            .background(ClassPulseColors.surface)
            .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .stroke(ClassPulseColors.outline.opacity(0.6), lineWidth: 1)
            )
    }
}

extension View {
    func classPulseCard() -> some View {
        modifier(ClassPulseCardModifier())
    }
}
