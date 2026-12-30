import SwiftUI
import Combine
import AVKit

@main
struct BloodMobileApp: App {
    var body: some Scene {
        WindowGroup { LibraryView().tint(.red) }
    }
}

private struct LibraryView: View {
    @State private var address = ""
    @State private var query = ""
    @State private var channels: [Channel] = []
    @State private var active: Channel?
    @State private var loading = false
    @State private var failed = false

    private var results: [Channel] {
        query.isEmpty ? channels : channels.filter {
            $0.name.localizedCaseInsensitiveContains(query) ||
            ($0.group ?? "").localizedCaseInsensitiveContains(query)
        }
    }

    var body: some View {
        NavigationStack {
            List {
                Section("Source") {
                    TextField("HTTPS · M3U / HLS", text: $address)
                        .keyboardType(.URL)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                        .privacySensitive()
                        .disabled(loading)
                    Button {
                        guard let url = Channel.source(address) else { return }
                        loading = true
                        failed = false
                        Task {
                            defer { loading = false }
                            do {
                                channels = try await Catalog.load(url)
                                query = ""
                                address = ""
                            } catch {
                                failed = true
                            }
                        }
                    } label: {
                        if loading { ProgressView() }
                        else { Label("Load channels", systemImage: "arrow.down.circle") }
                    }
                    .disabled(loading || Channel.source(address) == nil)
                    if failed {
                        Text("Unable to load channels. Check the HTTPS address and playlist.")
                            .foregroundStyle(.secondary)
                    }
                }
                Section("Channels") {
                    ForEach(results) { channel in
                        Button { active = channel } label: {
                            HStack {
                                VStack(alignment: .leading) {
                                    Text(verbatim: channel.name).foregroundStyle(.primary)
                                    if let group = channel.group, !group.isEmpty {
                                        Text(verbatim: group).font(.caption).foregroundStyle(.secondary)
                                    }
                                }
                                Spacer()
                                Image(systemName: "play.circle.fill").font(.title2)
                            }
                        }
                    }
                }
            }
            .navigationTitle("Blood Mobile")
            .searchable(text: $query, prompt: "Search channels")
            .sheet(item: $active) { channel in
                if let url = Channel.source(channel.url) {
                    PlaybackView(url: url, name: channel.name)
                }
            }
        }
    }
}

private struct PlaybackView: View {
    let url: URL
    let name: String
    @Environment(\.dismiss) private var dismiss
    @State private var player = AVPlayer()
    @State private var failed = false

    var body: some View {
        NavigationStack {
            VideoPlayer(player: player)
                .background(.black)
                .navigationTitle(Text(verbatim: name))
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .confirmationAction) {
                        Button("Close") { dismiss() }
                    }
                }
                .overlay {
                    if failed { Text("Playback failed.").foregroundStyle(.white).padding().background(.black) }
                }
                .onAppear {
                    player.replaceCurrentItem(with: AVPlayerItem(url: url))
                    player.play()
                }
                .onReceive(player.publisher(for: \.currentItem).compactMap { $0 }
                    .map { $0.publisher(for: \.status) }.switchToLatest()) { status in
                    failed = status == .failed
                }
                .onDisappear {
                    player.pause()
                    player.replaceCurrentItem(with: nil)
                }
        }
    }
}
