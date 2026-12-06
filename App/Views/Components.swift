import RoyaleCore
import SwiftUI

struct CardTile: View {
    let card: Card
    var showLevel = true
    var topMaxLevel = 16

    var body: some View {
        VStack(spacing: 2) {
            AsyncImage(url: card.iconUrls?.medium) { image in
                image.resizable().scaledToFit()
            } placeholder: {
                RoundedRectangle(cornerRadius: 6).fill(.gray.opacity(0.3))
                    .overlay(Text(card.name).font(.system(size: 8)).multilineTextAlignment(.center).padding(2))
            }
            .aspectRatio(0.83, contentMode: .fit)
            HStack(spacing: 4) {
                if let cost = card.cost {
                    Text("\(cost)").font(.caption2.bold())
                        .padding(.horizontal, 4)
                        .background(Capsule().fill(Color.purple))
                }
                if showLevel, let lvl = card.normalizedLevel(topMaxLevel: topMaxLevel) {
                    Text("Nv \(lvl)").font(.caption2).foregroundStyle(.secondary)
                }
            }
        }
    }
}

struct DeckGrid: View {
    let cards: [Card]
    var showLevel = true

    var body: some View {
        let top = cards.compactMap(\.maxLevel).max() ?? 16
        LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 8), count: 4), spacing: 8) {
            ForEach(cards) { card in
                CardTile(card: card, showLevel: showLevel, topMaxLevel: top)
            }
        }
    }
}

struct InsightRow: View {
    let insight: Insight

    var color: Color {
        switch insight.severity {
        case .critical: return .red
        case .warning: return .orange
        case .info: return .blue
        }
    }

    var icon: String {
        switch insight.severity {
        case .critical: return "xmark.octagon.fill"
        case .warning: return "exclamationmark.triangle.fill"
        case .info: return "info.circle.fill"
        }
    }

    var body: some View {
        HStack(alignment: .top, spacing: 10) {
            Image(systemName: icon).foregroundStyle(color)
            VStack(alignment: .leading, spacing: 2) {
                Text(insight.title).font(.subheadline.bold())
                Text(insight.detail).font(.caption).foregroundStyle(.secondary)
            }
        }
    }
}

struct ErrorBanner: View {
    @EnvironmentObject var model: AppModel

    var body: some View {
        if let msg = model.errorMessage {
            Text(msg)
                .font(.caption)
                .padding(10)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(RoundedRectangle(cornerRadius: 8).fill(Color.red.opacity(0.25)))
        }
    }
}

struct ElixirBar: View {
    let value: Double

    var body: some View {
        HStack(spacing: 2) {
            ForEach(0..<10, id: \.self) { i in
                let fill = min(1, max(0, value - Double(i)))
                ZStack(alignment: .leading) {
                    RoundedRectangle(cornerRadius: 2).fill(Color.purple.opacity(0.2))
                    GeometryReader { geo in
                        RoundedRectangle(cornerRadius: 2).fill(Color.purple)
                            .frame(width: geo.size.width * fill)
                    }
                }
                .frame(height: 14)
            }
        }
    }
}
