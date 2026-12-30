import AppKit
import PlumeCore
import SwiftUI

@main
struct PlumeMenuBarApp: App {
    @StateObject private var viewModel = PlumeViewModel()

    init() {
        NSApplication.shared.setActivationPolicy(.accessory)
    }

    var body: some Scene {
        MenuBarExtra {
            MenuBarContentView(viewModel: viewModel)
                .frame(width: 396, height: 560)
        } label: {
            Image(nsImage: MenuBarIcon.makeTemplateIcon())
                .accessibilityLabel("Plume")
        }
        .menuBarExtraStyle(.window)
    }
}

enum MenuBarIcon {
    static func makeTemplateIcon() -> NSImage {
        let size = NSSize(width: 18, height: 18)
        let image = NSImage(size: size, flipped: false) { _ in
            NSColor.labelColor.setStroke()
            NSColor.labelColor.setFill()

            // Crisp stylized plume curve flowing down into a downward chevron
            let feather = NSBezierPath()
            feather.lineWidth = 1.65
            feather.lineCapStyle = .round
            feather.lineJoinStyle = .round
            // Feather spine curving from top-right to center-bottom
            feather.move(to: NSPoint(x: 13.8, y: 15.2))
            feather.curve(
                to: NSPoint(x: 9.0, y: 4.5),
                controlPoint1: NSPoint(x: 10.6, y: 13.8),
                controlPoint2: NSPoint(x: 8.8, y: 9.5)
            )
            // Outer vane silhouette
            feather.move(to: NSPoint(x: 13.8, y: 15.2))
            feather.curve(
                to: NSPoint(x: 13.2, y: 10.2),
                controlPoint1: NSPoint(x: 15.1, y: 13.6),
                controlPoint2: NSPoint(x: 14.6, y: 11.4)
            )
            feather.curve(
                to: NSPoint(x: 9.4, y: 7.4),
                controlPoint1: NSPoint(x: 11.9, y: 9.0),
                controlPoint2: NSPoint(x: 10.4, y: 8.4)
            )
            feather.move(to: NSPoint(x: 12.2, y: 14.6))
            feather.curve(
                to: NSPoint(x: 7.4, y: 11.2),
                controlPoint1: NSPoint(x: 9.6, y: 14.4),
                controlPoint2: NSPoint(x: 7.8, y: 12.9)
            )
            feather.curve(
                to: NSPoint(x: 8.8, y: 7.5),
                controlPoint1: NSPoint(x: 7.1, y: 9.6),
                controlPoint2: NSPoint(x: 7.8, y: 8.4)
            )
            feather.stroke()

            // Downward download chevron at bottom
            let chevron = NSBezierPath()
            chevron.lineWidth = 1.85
            chevron.lineCapStyle = .round
            chevron.lineJoinStyle = .round
            chevron.move(to: NSPoint(x: 5.0, y: 6.2))
            chevron.line(to: NSPoint(x: 9.0, y: 2.4))
            chevron.line(to: NSPoint(x: 13.0, y: 6.2))
            chevron.stroke()

            return true
        }
        image.isTemplate = true
        return image
    }
}
