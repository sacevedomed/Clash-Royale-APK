import ActivityKit
import SwiftUI
import WidgetKit

@main
struct RoyaleCoachWidgets: WidgetBundle {
    var body: some Widget {
        MatchLiveActivity()
    }
}

/// Lo que se ve en la Dynamic Island y en la pantalla bloqueada durante la partida.
struct MatchLiveActivity: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: MatchActivityAttributes.self) { context in
            // Pantalla bloqueada / banner
            VStack(alignment: .leading, spacing: 6) {
                HStack {
                    Text("Rival: \(String(format: "%.1f", context.state.elixir)) elixir").bold()
                    Spacer()
                    Text(context.state.clock).monospacedDigit()
                }
                Text(handText(context.state)).font(.caption)
                Text(context.state.tip).font(.caption).foregroundStyle(.orange)
            }
            .padding()
            .activityBackgroundTint(.black.opacity(0.8))
        } dynamicIsland: { context in
            DynamicIsland {
                DynamicIslandExpandedRegion(.leading) {
                    Label(String(format: "%.0f", context.state.elixir), systemImage: "drop.fill")
                        .foregroundStyle(.purple)
                }
                DynamicIslandExpandedRegion(.trailing) {
                    Text(context.state.clock).monospacedDigit()
                }
                DynamicIslandExpandedRegion(.center) {
                    Text(context.state.phase).font(.caption2)
                }
                DynamicIslandExpandedRegion(.bottom) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(handText(context.state)).font(.caption2)
                        Text(context.state.tip).font(.caption2).foregroundStyle(.orange).lineLimit(2)
                    }
                }
            } compactLeading: {
                Label(String(format: "%.0f", context.state.elixir), systemImage: "drop.fill")
                    .foregroundStyle(.purple)
            } compactTrailing: {
                Text(context.state.next.map { "→ \($0)" } ?? context.state.clock)
                    .font(.caption2)
                    .lineLimit(1)
            } minimal: {
                Text(String(format: "%.0f", context.state.elixir)).foregroundStyle(.purple)
            }
        }
    }

    private func handText(_ s: MatchActivityAttributes.ContentState) -> String {
        let cards = s.hand + Array(repeating: "?", count: s.unknownSlots)
        return "Mano: " + cards.joined(separator: " · ")
    }
}
