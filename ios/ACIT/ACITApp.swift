import SwiftUI
import UniformTypeIdentifiers

@main
struct ACITApp: App {
    var body: some Scene { WindowGroup { ControlView() } }
}

private struct ControlView: View {
    @Environment(\.scenePhase) private var scenePhase
    @State private var mode: PlaybackBackend = .frames
    @State private var source: PlaybackConfig.Source = .synthetic
    @State private var width = 640
    @State private var fps = 30
    @State private var loop = false
    @State private var quarterTurns: UInt32 = 0
    @State private var mirror = false
    @State private var crop = false
    @State private var picking = false
    @State private var task: Task<Void, Never>?
    @State private var producer: Task<Void, Never>?
    @State private var activeConfig: PlaybackConfig?
    @State private var control: PlaybackControl?
    @State private var preview: Preview?
    @State private var paused = false
    @State private var pauseRevision: UInt64 = 0
    @State private var generation = 0
    @State private var status = "Idle"

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    Picker("Mode", selection: $mode) {
                        ForEach(PlaybackBackend.allCases) { Text($0.rawValue).tag($0) }
                    }
                    Text(mode.detail).foregroundStyle(.secondary)
                }.disabled(task != nil)
                if mode.canStart {
                    Section {
                        Picker("Resolution", selection: $width) {
                            ForEach([320, 640, 1280], id: \.self) { Text("\($0) × \($0 * 9 / 16)") }
                        }
                        Picker("Target frame rate", selection: $fps) {
                            ForEach([15, 24, 30], id: \.self) { Text("\($0) FPS") }
                        }
                        if let activeConfig {
                            Button(action: restartOutput) {
                                Text("Restart with output settings").frame(minHeight: 44)
                            }
                            .disabled(activeConfig.width == width && activeConfig.fps == fps)
                        }
                    }
                    Section {
                        if mode == .frames {
                            Button("Choose image or video") { picking = true }
                            Button("Use test pattern") { source = .synthetic }
                            Text(source.url == nil ? "Source: synthetic color bars" : "Source: selected media")
                            Toggle("Loop video", isOn: $loop)
                        }
                        Picker("Rotation", selection: $quarterTurns) {
                            Text("0°").tag(UInt32(0))
                            Text("90° clockwise").tag(UInt32(1))
                            Text("180°").tag(UInt32(2))
                            Text("270° clockwise").tag(UInt32(3))
                        }
                        Toggle("Mirror horizontally", isOn: $mirror)
                        Toggle("Crop to fill", isOn: $crop)
                    }.disabled(task != nil)
                }
                Section {
                    HStack {
                        Button("Start") { start() }.disabled(task != nil || !mode.canStart)
                        Button(paused ? "Resume" : "Pause", action: togglePause).disabled(task == nil)
                        Button("Stop", role: .destructive) { stop("Stopped") }.disabled(task == nil)
                    }.buttonStyle(.bordered)
                    if let preview {
                        Image(decorative: preview.image, scale: 1)
                            .resizable().scaledToFit().accessibilityLabel("Test frame preview")
                    }
                    Text(status)
                }
            }
            .navigationTitle("ACIT")
            .fileImporter(isPresented: $picking, allowedContentTypes: [.image, .movie], onCompletion: select)
            .onChange(of: scenePhase) { _, phase in
                if phase == .background && task != nil {
                    stop("Stopped when ACIT moved to the background")
                }
            }
            .onDisappear { if task != nil { stop("Stopped") } }
        }
    }

    private func select(_ result: Result<URL, Error>) {
        do {
            let url = try result.get()
            let type = UTType(filenameExtension: url.pathExtension)
            if type?.conforms(to: .image) == true {
                source = .image(url)
            } else if type?.conforms(to: .movie) == true {
                source = .video(url)
            } else {
                throw PlaybackError.invalidSource
            }
        } catch {
            status = error.localizedDescription
        }
    }

    private func restartOutput() {
        guard let activeConfig, activeConfig.width != width || activeConfig.fps != fps else { return }
        stop("Restarting with new output settings")
        start(restarting: true)
    }

    private func start(restarting: Bool = false) {
        guard task == nil, let input = mode.source(for: source) else { return }
        generation += 1
        let token = generation
        let control = PlaybackControl()
        self.control = control
        pauseRevision = 0
        let config = PlaybackConfig(source: input,
                                    width: width, height: width * 9 / 16, fps: fps, loop: mode == .frames && loop,
                                    quarterTurns: quarterTurns, mirror: mirror, fill: crop)
        activeConfig = config
        let previous = producer
        status = restarting ? "Restarting with new output settings" : "Opening source"
        task = Task { @MainActor in
            await previous?.value
            guard generation == token, !Task.isCancelled else { return }
            let session = Playback.open(config: config, control: control)
            producer = session.producer
            do {
                for try await frame in session.frames {
                    guard generation == token, !Task.isCancelled else { return }
                    if !paused {
                        preview = frame
                        let rate = frame.deliveredFPS.map { String(format: " · %.1f delivered FPS", $0) } ?? ""
                        let latency = String(format: "%.1f ms to callback", frame.callbackMilliseconds)
                        status = "Frame \(frame.sequence) · RGBA \(frame.image.width)×\(frame.image.height) · " +
                            "\(frame.presentationNs / 1_000_000) ms media time\(rate) · \(latency) · \(frame.dropped) preview drops"
                    }
                }
                if generation == token { stop("End of source") }
            } catch {
                if generation == token { stop(error.localizedDescription) }
            }
        }
    }

    private func togglePause() {
        guard let activeControl = control else { return }
        paused.toggle()
        let requested = paused
        pauseRevision += 1
        let revision = pauseRevision
        status = requested ? "Paused" : "Resuming"
        Task { await activeControl.setPaused(requested, revision: revision) }
    }

    private func stop(_ message: String) {
        generation += 1
        task?.cancel()
        producer?.cancel()
        task = nil
        activeConfig = nil
        control = nil
        paused = false
        preview = nil
        status = message
    }
}
