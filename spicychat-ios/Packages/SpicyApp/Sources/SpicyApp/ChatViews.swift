#if os(iOS)
import JoiKit
import PhotosUI
import QuickLook
import SwiftUI
import UniformTypeIdentifiers

/// A chat, private or group.
struct ChatView: View {
    let app: AppModel
    @Bindable var model: ChatModel
    @State private var video: VideoModel?
    @State private var wakes = false
    @State private var members = false
    @State private var shownFile: URL?
    @State private var full: SentImage?
    /// Whether the end of the chat stays in sight: until the user scrolls up, and again once they are back at the end.
    @State private var follows = true
    private static let end = "end"

    /// What moves the end of the chat.
    private struct End: Equatable {
        let height: CGFloat
        let last: String?
        let said: [Int]
        let text: [Int]
    }

    @Environment(\.scenePhase) private var scene

    var body: some View {
        content
            .background { if let video { VideoBackground(video: video) } }
            .safeAreaInset(edge: .bottom, spacing: 0) { Composer(model: model, onSend: { follows = true; video?.hush() }, onStop: { video?.hush() }) }
            .navigationTitle(model.title).navigationBarTitleDisplayMode(.inline)
            .toolbar { toolbar }
            // she stands in a dark room
            .preferredColorScheme(video == nil ? nil : .dark)
            .task(id: scene == .background) {
                // iOS ends connections in the background: they are made anew when the app is back
                guard scene != .background else { return }
                await model.follow()
            }
            .task(id: video.map(ObjectIdentifier.init)) { await video?.follow() }
            .onChange(of: video == nil) { model.speaks = video != nil }
            .onAppear {
                follows = true
                model.visible = true
                model.seen()
            }
            .onDisappear { model.visible = false }
            .onChange(of: scene) {
                model.visible = scene == .active
                model.seen()
                if scene == .background { video = nil }
            }
            .sheet(isPresented: $wakes) { WakesView(model: model) }
            .sheet(isPresented: $members) { MembersView(model: model) }
            .quickLookPreview($shownFile)
            .onChange(of: video != nil) { VoicePlayer.shared.stop() }
            .onDisappear { VoicePlayer.shared.stop() }
            .fullScreenCover(item: $full) { FullImage(image: $0) }
            .alert("SpicyChat", isPresented: Binding { model.error != nil } set: { if !$0 { model.error = nil } }) {
                Button("OK") {}
            } message: {
                Text(model.error ?? "")
            }
            .confirmationDialog("Take back what came after?", isPresented: Binding { model.asked != nil } set: { if !$0 { model.asked = nil } }, titleVisibility: .visible) {
                Button("Take back", role: .destructive, action: model.rollBack)
            } message: {
                Text("What was said after this message (\(model.asked?.count ?? 0)) is taken back, with the memories, summaries and files made since. This cannot be undone.")
            }
    }

    /// In a video chat she is seen above the last words, in half of what the keyboard leaves.
    private var content: some View {
        GeometryReader { space in talk(space.size.height).padding(.top, video == nil ? 0 : space.size.height / 2) }
    }

    /// - Parameter height: what the keyboard leaves; the end is shown again when it changes.
    private func talk(_ height: CGFloat) -> some View {
        ScrollViewReader { reader in
            ScrollView {
                LazyVStack(spacing: 10) {
                    if model.more {
                        ProgressView().onAppear { Task { await model.loadEarlier() } }
                    }
                    ForEach(model.entries, id: \.id) { entry in
                        EntryView(entry: entry, over: video != nil, model: model, openFile: open) { full = SentImage(id: $0) }
                    }
                    ForEach(model.turns) { turn in
                        ForEach(turn.said, id: \.id) { said in EntryView(entry: said, over: video != nil, model: model, openFile: open) { full = SentImage(id: $0) } }
                        Bubble(name: model.isGroup ? turn.name : nil, picture: turn.picture, mine: false, over: video != nil) {
                            if turn.text.isEmpty { Text("Typing…").foregroundStyle(.secondary) } else { Text(Words.styled(turn.text)) }
                        }
                    }
                    Color.clear.frame(height: 1).id(Self.end).onAppear { follows = true }
                }
                .padding(.horizontal, 12).padding(.vertical, 10)
            }
            .defaultScrollAnchor(.bottom)
            .simultaneousGesture(DragGesture(minimumDistance: 8).onChanged { if $0.translation.height > 0 { follows = false } })
            .onChange(of: End(height: height, last: model.entries.last?.id, said: model.turns.map(\.said.count), text: model.turns.map(\.text.count))) {
                guard follows else { return }
                Task {
                    reader.scrollTo(Self.end, anchor: .bottom)
                    // the heights of rows not drawn yet were guessed: again, now that they are
                    try? await Task.sleep(for: .milliseconds(120))
                    if follows { reader.scrollTo(Self.end, anchor: .bottom) }
                }
            }
            .scrollDismissesKeyboard(.interactively)
            .overlay(alignment: .top) {
                if !model.online, model.chat != nil { Text("Connecting…").font(.caption).padding(6).background(.thinMaterial, in: .capsule).padding(.top, 6) }
            }
        }
    }

    @ToolbarContentBuilder private var toolbar: some ToolbarContent {
        ToolbarItem(placement: .principal) {
            HStack(spacing: 8) {
                PictureView(id: model.chat?.picture, symbol: model.isGroup ? "person.3.fill" : "person.fill").frame(width: 30, height: 30).clipShape(.circle)
                Text(model.title).font(.headline).lineLimit(1)
            }
        }
        ToolbarItemGroup(placement: .topBarTrailing) {
            if model.chat?.video == true, let joi = model.chat?.joi {
                Button(video == nil ? "Video chat" : "End the video chat", systemImage: video == nil ? "video" : "video.slash") {
                    if video != nil {
                        video = nil
                    } else if let api = app.api {
                        video = VideoModel(chat: model.id, joi: joi, api: api, page: Bundle.main.resourceURL?.appendingPathComponent("Renderer"))
                    }
                }
            }
            Menu("More", systemImage: "ellipsis.circle") {
                Button("Undo", systemImage: "arrow.uturn.backward", action: model.undo).disabled(model.busy)
                if let video, video.aloud {
                    Button(video.muted ? "Turn the voice on" : "Turn the voice off", systemImage: video.muted ? "speaker.wave.2" : "speaker.slash") { video.muted.toggle() }
                }
                if model.isGroup {
                    Button("Let them talk", systemImage: "bubble.left.and.bubble.right") { model.run { api, id in try await api.act(id, "talk") } }.disabled(model.busy)
                    Button("Who is here", systemImage: "person.3") { members = true }
                }
                Button("Writing on their own", systemImage: "clock") { wakes = true }
            }
        }
    }

    private func open(_ file: TalkFile) {
        model.run { api, id in shownFile = try await api.downloadFile(id, file) }
    }
}

/// The words of a message with its Markdown.
enum Words {
    static func styled(_ text: String) -> AttributedString {
        (try? AttributedString(markdown: text, options: .init(interpretedSyntax: .inlineOnlyPreservingWhitespace, failurePolicy: .returnPartiallyParsedIfPossible))) ?? AttributedString(text)
    }
}

struct Bubble<Content: View>: View {
    let name: String?
    let picture: String?
    let mine: Bool
    /// Over her body in a video chat.
    let over: Bool
    @ViewBuilder let content: Content

    var body: some View {
        HStack(alignment: .bottom, spacing: 8) {
            if mine { Spacer(minLength: 50) } else { PictureView(id: picture).frame(width: 32, height: 32).clipShape(.circle) }
            VStack(alignment: .leading, spacing: 4) {
                if let name { Text(name).font(.caption.bold()).foregroundStyle(.secondary) }
                content
            }
            .padding(.horizontal, 13).padding(.vertical, 9)
            .foregroundStyle(mine ? AnyShapeStyle(.white) : AnyShapeStyle(.primary))
            .background(mine ? AnyShapeStyle(Color.accentColor.opacity(over ? 0.85 : 1)) : over ? AnyShapeStyle(.thinMaterial) : AnyShapeStyle(.background.secondary), in: .rect(cornerRadius: 18))
            if !mine { Spacer(minLength: 40) }
        }
    }
}

/// The emojis that stand at a message; nothing without any.
struct ReactionsView: View {
    let reactions: [TalkReaction]

    var body: some View {
        if !reactions.isEmpty {
            HStack(spacing: 4) {
                ForEach(Array(reactions.enumerated()), id: \.offset) { _, reaction in
                    Text(reaction.emoji).padding(.horizontal, 7).padding(.vertical, 2).background(.quaternary, in: .capsule)
                        .accessibilityLabel("\(reaction.name) reacted with \(reaction.emoji)")
                }
            }
        }
    }
}

/// What a persona asks the user to do, with the answers while it is open.
struct RequestView: View {
    let entry: TalkEntry
    let request: TalkRequest
    let model: ChatModel

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(request.text).font(.callout.weight(.medium))
            if model.isOpen(entry) {
                switch request.answer {
                case "yes_no":
                    HStack {
                        Button("Yes") { model.answer(entry, true) }.buttonStyle(.borderedProminent).foregroundStyle(.white)
                        Button("No") { model.answer(entry, false) }.buttonStyle(.bordered)
                    }
                case "action":
                    Button(request.actionName ?? "Do it") { model.grant(request) }.buttonStyle(.borderedProminent).foregroundStyle(.white)
                default:
                    if let field = request.field { Text(field).font(.caption).foregroundStyle(.secondary) }
                }
            }
        }
        .padding(.horizontal, 12).padding(.vertical, 8)
        .background(Color.orange.opacity(0.2), in: .rect(cornerRadius: 14))
        .overlay { RoundedRectangle(cornerRadius: 14).stroke(Color.orange.opacity(0.5)) }
    }
}

struct EntryView: View {
    let entry: TalkEntry
    let over: Bool
    let model: ChatModel
    let openFile: (TalkFile) -> Void
    let openImage: (String) -> Void

    var body: some View {
        switch entry.kind {
        case "user", "persona":
            Bubble(name: model.isGroup && entry.kind == "persona" ? entry.name : nil, picture: entry.picture, mine: entry.kind == "user", over: over) {
                if !entry.images.isEmpty {
                    ForEach(entry.images, id: \.self) { image in
                        Button { openImage(image) } label: {
                            PictureView(id: image, symbol: "photo", sent: true).frame(width: 200, height: 150).clipShape(.rect(cornerRadius: 10))
                        }
                        .accessibilityLabel("Image")
                    }
                }
                if !entry.text.isEmpty { Text(Words.styled(entry.text)) }
                ForEach(entry.files, id: \.id) { file in
                    if file.image == true {
                        let picture = SpicyServer.pictureID(model.id, file)
                        Button { openImage(picture) } label: {
                            PictureView(id: picture, symbol: "photo", sent: true).frame(width: 210, height: 280).clipShape(.rect(cornerRadius: 10))
                        }
                        .accessibilityLabel("Photo")
                    } else if let words = file.voice {
                        VoiceView(id: SpicyServer.pictureID(model.id, file), words: words, api: model.api)
                    } else {
                        Button { openFile(file) } label: { Label(file.name, systemImage: "doc").lineLimit(1) }
                    }
                }
                if let request = entry.request { RequestView(entry: entry, request: request, model: model) }
                ReactionsView(reactions: entry.reactions ?? [])
            }
            .contextMenu {
                if model.canReact(to: entry) {
                    Menu("React", systemImage: "face.smiling") {
                        ForEach(ChatModel.reactions, id: \.self) { emoji in Button(emoji) { model.react(to: entry, with: emoji) } }
                    }
                }
                if entry.reactions?.contains(where: \.mine) == true {
                    Button("Take the emoji back", systemImage: "face.dashed") { model.react(to: entry, with: nil) }
                }
                Button("Copy", systemImage: "doc.on.doc") { UIPasteboard.general.string = entry.words }
                if model.canRegenerate(entry) {
                    Button("Write it anew", systemImage: "arrow.triangle.2.circlepath") { model.regenerate(entry) }
                }
                if let sent = entry.sentAt { Text(sent.formatted(date: .abbreviated, time: .shortened)) }
                if let exchange = entry.exchange {
                    Button("Roll back to here", systemImage: "arrow.counterclockwise", role: .destructive) { model.askRollBack(to: exchange) }.disabled(model.busy)
                }
            }
        case "action":
            // what the user did, neither their words nor a note
            VStack(spacing: 4) {
                Text(entry.text).font(.callout.weight(.medium)).multilineTextAlignment(.center)
                ReactionsView(reactions: entry.reactions ?? [])
            }
                .padding(.horizontal, 14).padding(.vertical, 7)
                .background(Color.orange.opacity(0.2), in: .rect(cornerRadius: 16))
                .background(over ? AnyShapeStyle(.thinMaterial) : AnyShapeStyle(.clear), in: .rect(cornerRadius: 16))
                .overlay { RoundedRectangle(cornerRadius: 16).stroke(Color.orange.opacity(0.5)) }
                .contextMenu {
                    if let exchange = entry.exchange {
                        Button("Roll back to here", systemImage: "arrow.counterclockwise", role: .destructive) { model.askRollBack(to: exchange) }.disabled(model.busy)
                    }
                }
                .padding(.horizontal, 24).frame(maxWidth: .infinity)
        case "invitation":
            VStack(spacing: 8) {
                note("\(entry.name ?? "Somebody") would like \(entry.text) to come in" + (entry.accepted == false ? ": not now" : ""))
                if entry.accepted == nil, let exchange = entry.exchange {
                    HStack {
                        Button("Let them in") { answer(exchange, true) }.buttonStyle(.borderedProminent)
                        Button("No") { answer(exchange, false) }.buttonStyle(.bordered)
                    }
                }
            }
        case "silent":
            note("\(entry.name ?? "") says nothing")
        case "joined":
            note("\(entry.name ?? "") came in")
        case "left":
            note("\(entry.name ?? "") left")
        default:
            if !entry.text.isEmpty { note(entry.text) }
        }
    }

    private func answer(_ exchange: String, _ accepted: Bool) {
        model.run { api, id in try await api.answer(id, exchange: exchange, accepted: accepted) }
    }

    private func note(_ text: String) -> some View {
        Text(text).font(.caption).foregroundStyle(.secondary).multilineTextAlignment(.center).frame(maxWidth: .infinity)
    }
}

/// The field with what goes with the message, and the button that sends or stops.
struct Composer: View {
    @Bindable var model: ChatModel
    let onSend: () -> Void
    let onStop: () -> Void
    @State private var photos: [PhotosPickerItem] = []
    @State private var choosing = false
    @State private var importing = false
    @State private var taking = false

    var body: some View {
        VStack(spacing: 8) {
            if !model.attachments.isEmpty {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack {
                        ForEach(model.attachments) { item in
                            HStack(spacing: 6) {
                                Image(systemName: item.image ? "photo" : "doc")
                                Text(item.name).lineLimit(1)
                                Button("Remove", systemImage: "xmark.circle.fill") { model.remove(item) }.labelStyle(.iconOnly).disabled(model.sending)
                            }
                            .font(.caption).padding(8).background(.quaternary, in: .capsule)
                        }
                    }
                }
            }
            HStack(alignment: .bottom, spacing: 10) {
                Menu("Add", systemImage: "plus.circle.fill") {
                    if model.chat?.images == true {
                        if CameraView.available { Button("Take Photo", systemImage: "camera") { Task { await takePhoto() } } }
                        Button("Photo", systemImage: "photo") { choosing = true }
                    }
                    Button("File", systemImage: "doc") { importing = true }
                    Button("Paste", systemImage: "doc.on.clipboard") { paste() }
                }
                .labelStyle(.iconOnly).font(.title2)
                if !model.deeds.isEmpty, model.forced == nil {
                    Menu("Actions", systemImage: "bolt.circle.fill") {
                        ForEach(model.deeds, id: \.id) { deed in
                            Button(deed.persona.map { "\(deed.name) (\($0))" } ?? deed.name) {
                                if deed.asked.isEmpty { onSend() }
                                model.begin(deed)
                            }
                        }
                    }
                    .labelStyle(.iconOnly).font(.title2).tint(.orange)
                }
                TextField(model.forced?.field ?? "Message", text: $model.text, axis: .vertical).lineLimit(1...6)
                    .padding(.horizontal, 12).padding(.vertical, 7).background(.background, in: .rect(cornerRadius: 18))
                    .overlay { RoundedRectangle(cornerRadius: 18).stroke(model.forced == nil ? AnyShapeStyle(.quaternary) : AnyShapeStyle(Color.orange)) }
                if model.busy, !model.canSend {
                    Button("Stop", systemImage: "stop.circle.fill") {
                        onStop()
                        model.stop()
                    }
                    .labelStyle(.iconOnly).font(.title)
                } else {
                    Button("Send", systemImage: "arrow.up.circle.fill") {
                        onSend()
                        Task { await model.send() }
                    }
                    .labelStyle(.iconOnly).font(.title).disabled(!model.canSend)
                }
            }
        }
        .padding(.horizontal, 12).padding(.vertical, 8).background(.bar)
        .photosPicker(isPresented: $choosing, selection: $photos, maxSelectionCount: ChatModel.maxImages, matching: .images)
        .onChange(of: photos) {
            let picked = photos
            photos = []
            Task {
                for item in picked {
                    if let image = try? await item.loadTransferable(type: PickedImage.self) { model.attach(image.url, name: "Photo", image: true) }
                }
            }
        }
        .alert(model.asking?.name ?? "", isPresented: Binding { model.asking != nil } set: { if !$0 { model.asking = nil } }, presenting: model.asking) { deed in
            ForEach(Array(deed.asked.enumerated()), id: \.offset) { place, name in
                TextField(name.isEmpty ? "What goes into it" : name, text: Binding {
                    model.entered.indices.contains(place) ? model.entered[place] : ""
                } set: { if model.entered.indices.contains(place) { model.entered[place] = $0 } })
            }
            Button("Cancel", role: .cancel) {}
            Button("Send") {
                onSend()
                model.perform(deed, model.entered)
            }
            .disabled(model.entered.contains { $0.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty })
        }
        .fullScreenCover(isPresented: $taking) {
            CameraView { photo in
                taking = false
                guard let photo else { return }
                Task {
                    do {
                        model.attach(try await CameraView.save(photo), name: "Photo", image: true)
                    } catch {
                        model.error = error.localizedDescription
                    }
                }
            }
            .ignoresSafeArea()
        }
        .fileImporter(isPresented: $importing, allowedContentTypes: [.item], allowsMultipleSelection: true) { result in
            guard let files = try? result.get() else { return }
            for file in files { take(file) }
        }
    }

    /// Opens the camera, once the user allows it.
    private func takePhoto() async {
        if await CameraView.allowed() {
            taking = true
        } else {
            model.error = "SpicyChat may not use the camera. You can allow it in the Settings of the iPhone, under Apps, SpicyChat."
        }
    }

    /// Takes the images and files of the clipboard. Words are pasted into the field itself.
    private func paste() {
        let copied = Clipboard.items(UIPasteboard.general.itemProviders)
        guard !copied.isEmpty else {
            model.error = "There is no image or file in the clipboard."
            return
        }
        Task {
            for item in copied {
                if item.image, model.chat?.images != true {
                    model.error = "This persona's model takes no images."
                    continue
                }
                do {
                    model.attach(try await item.copy(), name: item.name, image: item.image)
                } catch {
                    model.error = describe(error)
                }
            }
        }
    }

    /// Copies a chosen file: the app may read it only now.
    private func take(_ file: URL) {
        let allowed = file.startAccessingSecurityScopedResource()
        defer { if allowed { file.stopAccessingSecurityScopedResource() } }
        let copy = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        do {
            try FileManager.default.copyItem(at: file, to: copy)
            model.attach(copy, name: file.lastPathComponent, image: false)
        } catch {
            model.error = describe(error)
        }
    }
}

/// A photo from the library, copied to a temporary file.
struct PickedImage: Transferable {
    let url: URL

    static var transferRepresentation: some TransferRepresentation {
        FileRepresentation(importedContentType: .image) { received in
            let copy = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + "." + (received.file.pathExtension.isEmpty ? "img" : received.file.pathExtension))
            try FileManager.default.copyItem(at: received.file, to: copy)
            return PickedImage(url: copy)
        }
    }
}

struct SentImage: Identifiable {
    let id: String
}

struct FullImage: View {
    let image: SentImage
    @Environment(\.pictures) private var pictures
    @Environment(\.dismiss) private var dismiss
    @State private var loaded: UIImage?

    var body: some View {
        NavigationStack {
            ZStack {
                Color.black.ignoresSafeArea()
                if let loaded { Image(uiImage: loaded).resizable().scaledToFit() } else { ProgressView() }
            }
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Done") { dismiss() } } }
        }
        .task { loaded = await pictures?.load(image.id, sent: true) }
    }
}

/// Her body behind the chat.
struct VideoBackground: View {
    let video: VideoModel

    var body: some View {
        ZStack {
            Color(red: 0.067, green: 0.067, blue: 0.078)
            if let page = video.avatar.page { AvatarView(bridge: video.avatar.bridge, page: page) }
            switch video.avatar.status {
            case .loading(let what): label(what, waiting: true)
            case .failed(let why): label(why, waiting: false)
            case .none: label("She has no body to show.", waiting: false)
            case .shown: if !video.avatar.drawn { label("Drawing", waiting: true) }
            }
        }
        .ignoresSafeArea()
        .environment(\.colorScheme, .dark)
    }

    private func label(_ text: String, waiting: Bool) -> some View {
        VStack(spacing: 10) {
            if waiting { ProgressView() }
            Text(text).font(.callout).multilineTextAlignment(.center)
        }
        .padding(16).background(.thinMaterial, in: .rect(cornerRadius: 14)).padding(30)
    }
}

/// When the personas of a chat write on their own.
struct WakesView: View {
    let model: ChatModel
    @State private var times: WakeTimes?
    @State private var problem: String?
    @Environment(\.dismiss) private var dismiss

    private let waits = [15, 30, 60, 120, 180, 240, 360, 480, 720, 1440, 2880, 4320, 10080]

    var body: some View {
        NavigationStack {
            Form {
                if let now = times {
                    Toggle("They write on their own", isOn: field(\.on, now))
                    if now.on {
                        Section("Wait") {
                            wait("At least", field(\.shortest, now))
                            wait("At most", field(\.longest, now))
                            Stepper("Without an answer: \(now.most)", value: field(\.most, now), in: 1...20)
                        }
                        Section("Quiet hours") {
                            DatePicker("From", selection: clock(\.quietFrom, now), displayedComponents: .hourAndMinute)
                            DatePicker("To", selection: clock(\.quietTo, now), displayedComponents: .hourAndMinute)
                        }
                    }
                } else if problem == nil {
                    ProgressView()
                }
                if let problem { Text(problem).foregroundStyle(.red) }
            }
            .navigationTitle("Writing on their own").navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) { Button("Save") { Task { await save() } }.disabled(times == nil) }
            }
        }
        .task {
            do { times = try await model.api.wakes(model.id) } catch { problem = describe(error) }
        }
    }

    private func field<T>(_ path: WritableKeyPath<WakeTimes, T>, _ now: WakeTimes) -> Binding<T> {
        Binding { (times ?? now)[keyPath: path] } set: { times?[keyPath: path] = $0 }
    }

    private func wait(_ label: String, _ minutes: Binding<Int>) -> some View {
        Picker(label, selection: minutes) {
            ForEach(Set(waits + [minutes.wrappedValue]).sorted(), id: \.self) { value in
                Text(Duration.seconds(value * 60).formatted(.units(allowed: [.days, .hours, .minutes], width: .wide))).tag(value)
            }
        }
    }

    /// Minutes of the day as a time of today.
    private func clock(_ path: WritableKeyPath<WakeTimes, Int>, _ now: WakeTimes) -> Binding<Date> {
        let start = Calendar.current.startOfDay(for: Date())
        return Binding {
            let minutes = (times ?? now)[keyPath: path]
            return Calendar.current.date(bySettingHour: minutes / 60 % 24, minute: minutes % 60, second: 0, of: start) ?? start
        } set: {
            let parts = Calendar.current.dateComponents([.hour, .minute], from: $0)
            times?[keyPath: path] = (parts.hour ?? 0) * 60 + (parts.minute ?? 0)
        }
    }

    private func save() async {
        guard var asked = times else { return }
        // the quiet hours are those of where the user is
        asked.zone = TimeZone.current.identifier
        do {
            _ = try await model.api.setWakes(model.id, asked)
            dismiss()
        } catch {
            problem = describe(error)
        }
    }
}

/// Who is in a group chat; one of them can be given the word.
struct MembersView: View {
    let model: ChatModel
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            List(model.chat?.members ?? [], id: \.id) { member in
                HStack {
                    PictureView(id: member.picture).frame(width: 40, height: 40).clipShape(.circle)
                    Text(member.name)
                    Spacer()
                    Button("Let speak") {
                        model.run { api, id in try await api.speak(id, member: member.id) }
                        dismiss()
                    }
                    .disabled(model.busy)
                }
            }
            .navigationTitle("Who is here").navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Done") { dismiss() } } }
        }
    }
}
#endif
