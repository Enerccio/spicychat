#if os(iOS)
import SwiftUI

/// The whole app.
public struct RootView: View {
    @Bindable var app: AppModel

    public init(app: AppModel) {
        self.app = app
    }

    public var body: some View {
        Group {
            switch app.phase {
            case .setup: NavigationStack { SetupView(app: app) }
            case .working(let what): WaitView(text: what, cancel: app.cancel)
            case .pairing(let grant): PairingView(code: grant.userCode, address: grant.verificationUriComplete, cancel: app.cancel)
            case .unencrypted(let host): UnencryptedView(host: host, pair: app.pairUnencrypted, cancel: app.cancel)
            case .ready: ready
            }
        }
        .onOpenURL { app.open($0) }
    }

    private var ready: some View {
        NavigationStack(path: $app.path) {
            GroupView(app: app, group: nil)
                .navigationDestination(for: AppModel.Place.self) { place in
                    switch place {
                    case .group(let id): GroupView(app: app, group: id)
                    case .chat(let id): if let model = app.model(id) { ChatView(app: app, model: model).id(id) }
                    }
                }
        }
        .environment(\.pictures, app.api.map(Pictures.init))
        .alert("SpicyChat", isPresented: Binding { app.error != nil } set: { if !$0 { app.error = nil } }) {
            Button("OK") {}
        } message: {
            Text(app.error ?? "")
        }
    }
}

struct SetupView: View {
    @Bindable var app: AppModel
    @FocusState private var focused: Bool

    var body: some View {
        Form {
            Section {
                TextField("chat.example.com", text: $app.serverText)
                    .textInputAutocapitalization(.never).autocorrectionDisabled().keyboardType(.URL).submitLabel(.go).focused($focused)
                    .onSubmit(app.connect)
                Button("Connect", action: app.connect).disabled(app.serverText.isEmpty)
            } header: {
                Text("Your server")
            } footer: {
                Text("Or open User settings, Access, Pair a device on the server's page and scan the code with the camera.")
            }
            if let error = app.error { Section { Text(error).foregroundStyle(.red) } }
        }
        .navigationTitle("SpicyChat")
        .onAppear { focused = app.serverText.isEmpty }
    }
}

struct WaitView: View {
    let text: String
    let cancel: () -> Void

    var body: some View {
        VStack(spacing: 20) {
            ProgressView()
            Text(text)
            Button("Cancel", action: cancel)
        }
        .padding()
    }
}

struct PairingView: View {
    let code: String
    let address: String
    let cancel: () -> Void

    var body: some View {
        VStack(spacing: 20) {
            Text("Approve this phone").font(.title2.bold())
            Text("Log in to the server and enter this code in User settings, Access, Connect a device.").multilineTextAlignment(.center)
            Text(code).font(.system(.largeTitle, design: .monospaced).bold()).textSelection(.enabled)
            if let url = URL(string: address) { Link("Open the server's page", destination: url) }
            ProgressView()
            Button("Cancel", action: cancel)
        }
        .padding()
    }
}

struct UnencryptedView: View {
    let host: String
    let pair: () -> Void
    let cancel: () -> Void

    var body: some View {
        VStack(spacing: 20) {
            Image(systemName: "lock.open").font(.largeTitle).foregroundStyle(.orange)
            Text("The connection to \(host) is not encrypted").font(.title3.bold()).multilineTextAlignment(.center)
            Text("Everything you write, and the key of this phone, can be read on the way. Go on only in a network you trust.").multilineTextAlignment(.center)
            Button("Pair anyway", action: pair).buttonStyle(.borderedProminent)
            Button("Cancel", action: cancel)
        }
        .padding()
    }
}

/// The groups, personas and group chats in a group, or at the top.
struct GroupView: View {
    let app: AppModel
    let group: String?
    @State private var settings = false
    @Environment(\.scenePhase) private var scene

    private let columns = [GridItem(.adaptive(minimum: 155), spacing: 14)]

    var body: some View {
        ScrollView {
            LazyVGrid(columns: columns, spacing: 14) {
                ForEach(app.groups(in: group), id: \.id) { child in
                    Button { app.path.append(.group(child.id)) } label: {
                        Tile(picture: child.picture, name: child.name, detail: app.contents(of: child.id), unread: app.unread(in: child.id), symbol: "folder.fill")
                    }
                }
                ForEach(app.personas(in: group), id: \.id) { persona in
                    Button { Task { await app.open(persona) } } label: {
                        Tile(picture: persona.picture, name: persona.name + (persona.age.map { ", \($0)" } ?? ""), detail: persona.about, now: persona.now, unread: persona.unread, symbol: "person.fill")
                    }
                    .contextMenu {
                        ForEach(app.overview?.profiles ?? [], id: \.id) { profile in
                            Button("Chat as \(profile.name)", systemImage: "person.crop.circle") { Task { await app.open(persona, profile: profile.id) } }
                        }
                    }
                }
                ForEach(app.groupChats(in: group), id: \.id) { chat in
                    Button { app.openChat(chat.id) } label: {
                        Tile(picture: chat.picture, name: chat.name, detail: chat.members.joined(separator: ", "), unread: chat.unread, symbol: "person.3.fill")
                    }
                }
            }
            .buttonStyle(.plain)
            .padding(14)
        }
        .overlay {
            if app.groups(in: group).isEmpty, app.personas(in: group).isEmpty, app.groupChats(in: group).isEmpty {
                ContentUnavailableView("Nobody is here", systemImage: "person.crop.circle.badge.plus", description: Text("Personas and groups are made on the server's page."))
            }
        }
        .refreshable { await app.refresh() }
        // what the personas do now changes with the clock
        .task(id: scene) {
            while scene == .active, !Task.isCancelled {
                await app.refresh()
                try? await Task.sleep(for: .seconds(60))
            }
        }
        .navigationTitle(group.flatMap { app.group($0)?.name } ?? "SpicyChat")
        .toolbar {
            if group == nil {
                ToolbarItem(placement: .topBarTrailing) { Button("Settings", systemImage: "gearshape") { settings = true } }
            }
        }
        .sheet(isPresented: $settings) { SettingsView(app: app) }
    }
}

/// A card of the first page; all are of one size.
struct Tile: View {
    let picture: String?
    let name: String
    let detail: String
    /// What a persona does now by her schedule. It lies on the picture, so that the cards stay of one size.
    var now: String?
    let unread: Int
    let symbol: String

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            PictureView(id: picture, symbol: symbol)
                .frame(height: 150).frame(maxWidth: .infinity).clipped()
                .overlay(alignment: .bottomLeading) {
                    if let now {
                        Text(now).font(.caption).foregroundStyle(.white).lineLimit(2).padding(.horizontal, 8).padding(.vertical, 3)
                            .background(.black.opacity(0.65), in: .rect(cornerRadius: 10)).padding(8).accessibilityLabel("Now: \(now)")
                    }
                }
            VStack(alignment: .leading, spacing: 3) {
                Text(name).font(.headline).lineLimit(1).accessibilitySortPriority(1)
                // an empty text takes no space, and the tiles would not be of one size
                Text(detail.isEmpty ? " " : detail).font(.caption).foregroundStyle(.secondary).lineLimit(2, reservesSpace: true).accessibilityHidden(detail.isEmpty)
            }
            .padding(10)
        }
        .background(.background.secondary, in: .rect(cornerRadius: 16))
        .clipShape(.rect(cornerRadius: 16))
        .overlay(alignment: .topTrailing) {
            if unread > 0 {
                Text(unread > 99 ? "99+" : "\(unread)").font(.caption.bold()).foregroundStyle(.white).padding(.horizontal, 7).padding(.vertical, 3)
                    .background(.red, in: .capsule).padding(8).accessibilityLabel("\(unread) unread")
            }
        }
        .contentShape(.rect)
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(.isButton)
    }
}

struct SettingsView: View {
    @Bindable var app: AppModel
    @Environment(\.scenePhase) private var scene
    @Environment(\.dismiss) private var dismiss
    @State private var leaving = false

    var body: some View {
        NavigationStack {
            Form {
                Section("Notifications") {
                    if app.canChoosePushes, let push = app.push {
                        Toggle("Replies", isOn: Binding { push.replies } set: { on in Task { await app.register(replies: on, wakes: push.wakes) } })
                        Toggle("When a persona writes on their own", isOn: Binding { push.wakes } set: { on in Task { await app.register(replies: push.replies, wakes: on) } })
                    } else if app.push?.offered == true {
                        Text("Notifications of this app are off.")
                        if let url = URL(string: UIApplication.openNotificationSettingsURLString) { Link("Open the settings of iOS", destination: url) }
                    } else {
                        Text("The administrator of the server has not set up notifications for phones.").foregroundStyle(.secondary)
                    }
                }
                Section {
                    Toggle("Sounds", isOn: $app.sounds)
                } footer: {
                    Text("When you send a message, and when one comes in the open chat. Silent when the phone is, and in a video chat.")
                }
                Section("Server") {
                    Text(app.serverText).textSelection(.enabled)
                    Button("End the pairing", role: .destructive) { leaving = true }
                }
            }
            .navigationTitle("Settings").navigationBarTitleDisplayMode(.inline)
            .task(id: scene) { if scene == .active { await app.checkPushes() } }
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Done") { dismiss() } } }
            .confirmationDialog("End the pairing with the server?", isPresented: $leaving, titleVisibility: .visible) {
                Button("End the pairing", role: .destructive) {
                    dismiss()
                    app.signOut()
                }
            } message: {
                Text("The chats stay on the server.")
            }
        }
    }
}

// MARK: pictures

/// Loads pictures of the server, and keeps the last ones decoded.
final class Pictures: @unchecked Sendable {
    let api: any SpicyAPI
    private let decoded = NSCache<NSString, UIImage>()

    init(api: any SpicyAPI) {
        self.api = api
        decoded.countLimit = 150
    }

    func now(_ id: String) -> UIImage? {
        decoded.object(forKey: id as NSString)
    }

    /// - Parameter sent: an image sent into a chat, not a picture of somebody.
    func load(_ id: String, sent: Bool) async -> UIImage? {
        if let image = now(id) { return image }
        guard let data = try? await (sent ? api.image(id) : api.picture(id)), let image = UIImage(data: data) else { return nil }
        let ready = await image.byPreparingForDisplay() ?? image
        decoded.setObject(ready, forKey: id as NSString)
        return ready
    }
}

private struct PicturesKey: EnvironmentKey {
    static let defaultValue: Pictures? = nil
}

extension EnvironmentValues {
    var pictures: Pictures? {
        get { self[PicturesKey.self] }
        set { self[PicturesKey.self] = newValue }
    }
}

struct PictureView: View {
    let id: String?
    var symbol = "person.fill"
    var sent = false
    @Environment(\.pictures) private var pictures
    @State private var image: UIImage?

    var body: some View {
        ZStack {
            Rectangle().fill(.quaternary)
            if let image = image ?? id.flatMap({ pictures?.now($0) }) {
                Color.clear.overlay(alignment: .top) { Image(uiImage: image).resizable().scaledToFill() }.clipped()
            } else {
                Image(systemName: symbol).font(.title).foregroundStyle(.secondary)
            }
        }
        .task(id: id) {
            image = nil
            if let id { image = await pictures?.load(id, sent: sent) }
        }
        .accessibilityHidden(!sent)
    }
}
#endif
