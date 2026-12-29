// Written by tools/swift_protocol.py from the JSON Schemas of the server. Do not edit.

import Foundation

/// POST chats/{id}/act.
public struct Act: Codable, Hashable, Sendable {
    /// The id of the action (Chat.actions).
    public var action: String
    /// What goes into it, when it asks for one thing. arguments has it too, and counts when it is there.
    public var argument: String?
    /// What goes into it, in the order of ChatDeed.arguments.
    public var arguments: [String]?

    public init(action: String, argument: String? = nil, arguments: [String]? = nil) {
        self.action = action
        self.argument = argument
        self.arguments = arguments
    }
}

/// The event busy of a chat.
public struct Busy: Codable, Hashable, Sendable {
    /// Whether somebody answers or will.
    public var busy: Bool

    public init(busy: Bool) {
        self.busy = busy
    }
}

/// A private or a group chat.
public struct Chat: Codable, Hashable, Sendable {
    /// Its stable id.
    public var id: String
    /// What it is.
    public var kind: String
    /// The name of the persona or of the group chat.
    public var title: String
    /// The id of its picture.
    public var picture: String?
    /// The id of the persona of a private chat.
    public var persona: String?
    /// Her id in the calls of the core.
    public var joi: String?
    /// Who the user is in it.
    public var profile: Profile
    /// Who is in a group chat now; empty for a private chat.
    public var members: [ChatMember]
    /// Whether somebody in it can see images.
    public var images: Bool
    /// Whether it can be a video chat: she has a body to show.
    public var video: Bool
    /// Whether somebody is answering now.
    public var busy: Bool
    /// Whether messages can be tagged with an emoji (react): the medium of the chat has it.
    public var reactions: Bool?
    /// What the user can do in it instead of writing (act).
    public var actions: [ChatDeed]?

    public init(id: String, kind: String, title: String, picture: String? = nil, persona: String? = nil, joi: String? = nil, profile: Profile, members: [ChatMember], images: Bool, video: Bool, busy: Bool, reactions: Bool? = nil, actions: [ChatDeed]? = nil) {
        self.id = id
        self.kind = kind
        self.title = title
        self.picture = picture
        self.persona = persona
        self.joi = joi
        self.profile = profile
        self.members = members
        self.images = images
        self.video = video
        self.busy = busy
        self.reactions = reactions
        self.actions = actions
    }
}

/// Something the user can do in a chat instead of writing: an action set up at a persona or a group.
public struct ChatDeed: Codable, Hashable, Sendable {
    /// What act takes.
    public var id: String
    /// Its name, for a menu.
    public var name: String
    /// Whether the user is asked for something that goes into it.
    public var argument: Bool
    /// The names of what the user is asked for, in order: act takes one value for each. A single one may be empty.
    public var arguments: [String]?
    /// In a group chat the name of the persona whose action it is; null for one of a group.
    public var persona: String?

    public init(id: String, name: String, argument: Bool, arguments: [String]? = nil, persona: String? = nil) {
        self.id = id
        self.name = name
        self.argument = argument
        self.arguments = arguments
        self.persona = persona
    }
}

/// A persona who is in a group chat.
public struct ChatMember: Codable, Hashable, Sendable {
    /// The id of the member, for POST chats/{id}/speak.
    public var id: String
    /// Her id.
    public var persona: String
    /// Her name.
    public var name: String
    /// The id of her picture.
    public var picture: String?

    public init(id: String, persona: String, name: String, picture: String? = nil) {
        self.id = id
        self.persona = persona
        self.name = name
        self.picture = picture
    }
}

/// A group chat on the first page.
public struct GroupChatTile: Codable, Hashable, Sendable {
    /// Its stable id, which is also the id of the chat.
    public var id: String
    /// Its name.
    public var name: String
    /// The id of the group it is in, null at the top.
    public var group: String?
    /// The id of its picture.
    public var picture: String?
    /// The names of who is in it now.
    public var members: [String]
    /// How many lines in it were not read yet.
    public var unread: Int

    public init(id: String, name: String, group: String? = nil, picture: String? = nil, members: [String], unread: Int) {
        self.id = id
        self.name = name
        self.group = group
        self.picture = picture
        self.members = members
        self.unread = unread
    }
}

/// A group of personas and chats.
public struct GroupTile: Codable, Hashable, Sendable {
    /// Its stable id.
    public var id: String
    /// Its name.
    public var name: String
    /// The id of the group it is in, null at the top.
    public var parent: String?
    /// The id of its picture (GET pictures/{id}).
    public var picture: String?

    public init(id: String, name: String, parent: String? = nil, picture: String? = nil) {
        self.id = id
        self.name = name
        self.parent = parent
        self.picture = picture
    }
}

/// POST chats/{id}/answer: lets the persona somebody asked for into the group chat, or not; or yes or no to what a persona asks (TalkEntry.request).
public struct InvitationAnswer: Codable, Hashable, Sendable {
    /// The exchange of the invitation or the request.
    public var exchange: String
    /// Whether she may come, or yes.
    public var accepted: Bool

    public init(exchange: String, accepted: Bool) {
        self.exchange = exchange
        self.accepted = accepted
    }
}

/// The event message of GET events: a persona wrote.
public struct NewMessageEvent: Codable, Hashable, Sendable {
    /// The id of the chat.
    public var chat: String
    /// Her name.
    public var who: String
    /// The name of the group chat, null in a private chat.
    public var `where`: String?
    /// Whether she wrote on her own.
    public var woke: Bool

    public init(chat: String, who: String, `where`: String? = nil, woke: Bool) {
        self.chat = chat
        self.who = who
        self.`where` = `where`
        self.woke = woke
    }
}

/// POST chats/{id}/speak: gives a member of a group chat the word.
public struct NextSpeaker: Codable, Hashable, Sendable {
    /// The id of the member.
    public var member: String

    public init(member: String) {
        self.member = member
    }
}

/// An event with nothing to say: reload (read the entries of the chat again), body (read her body again), spoken (her speech is complete).
public struct Nothing: Codable, Hashable, Sendable {

    public init() {
    }
}

/// It was done.
public struct Ok: Codable, Hashable, Sendable {
    /// Always true.
    public var ok: Bool

    public init(ok: Bool) {
        self.ok = ok
    }
}

/// POST personas/{id}/chat: opens the private chat with her, which is made the first time. The body can be left out.
public struct OpenChat: Codable, Hashable, Sendable {
    /// The id of the profile, null for the preferred one.
    public var profile: String?

    public init(profile: String? = nil) {
        self.profile = profile
    }
}

/// GET overview: everything the first page of the app shows.
public struct Overview: Codable, Hashable, Sendable {
    /// The groups, each before the ones in it.
    public var groups: [GroupTile]
    /// All personas.
    public var personas: [PersonaTile]
    /// All group chats.
    public var groupChats: [GroupChatTile]
    /// Who the user can be.
    public var profiles: [Profile]

    public init(groups: [GroupTile], personas: [PersonaTile], groupChats: [GroupChatTile], profiles: [Profile]) {
        self.groups = groups
        self.personas = personas
        self.groupChats = groupChats
        self.profiles = profiles
    }
}

/// A persona on the first page.
public struct PersonaTile: Codable, Hashable, Sendable {
    /// Her stable id.
    public var id: String
    /// Her id in the calls of the core (jois/{id}/...), such as her body.
    public var joi: String
    /// Her name.
    public var name: String
    /// Her age.
    public var age: Int?
    /// The start of what is written about her, in one line.
    public var about: String
    /// What her schedule says she does now and where, in one line; null for nothing.
    public var now: String?
    /// The id of the group she is in, null at the top.
    public var group: String?
    /// The id of her picture.
    public var picture: String?
    /// How many of her messages in private chats were not read yet.
    public var unread: Int

    public init(id: String, joi: String, name: String, age: Int? = nil, about: String, now: String? = nil, group: String? = nil, picture: String? = nil, unread: Int) {
        self.id = id
        self.joi = joi
        self.name = name
        self.age = age
        self.about = about
        self.now = now
        self.group = group
        self.picture = picture
        self.unread = unread
    }
}

/// Who the user is in a chat.
public struct Profile: Codable, Hashable, Sendable {
    /// Its stable id.
    public var id: String
    /// The handle, which the user sees; the personas may call the user by another name.
    public var name: String
    /// The id of the picture.
    public var picture: String?
    /// Whether a new chat starts with it.
    public var preferred: Bool

    public init(id: String, name: String, picture: String? = nil, preferred: Bool) {
        self.id = id
        self.name = name
        self.picture = picture
        self.preferred = preferred
    }
}

/// PUT push: the phone of these credentials wants to be told by a push. Only for a paired phone.
public struct PushRegistration: Codable, Hashable, Sendable {
    /// Apple's token of the app on this phone, in hexadecimal digits.
    public var token: String
    /// A key of 32 random bytes in Base64, made by the phone: who wrote and the words are encrypted with it (AES-256-GCM: nonce, text and tag in one).
    public var key: String
    /// sandbox for an app installed by Xcode.
    public var environment: String?
    /// Whether it is told of replies; null is yes.
    public var replies: Bool?
    /// Whether it is told of a persona who writes on her own; null is yes.
    public var wakes: Bool?

    public init(token: String, key: String, environment: String? = nil, replies: Bool? = nil, wakes: Bool? = nil) {
        self.token = token
        self.key = key
        self.environment = environment
        self.replies = replies
        self.wakes = wakes
    }
}

/// GET push: whether this phone is told by a push.
public struct PushState: Codable, Hashable, Sendable {
    /// Whether the administrator set up a key.
    public var offered: Bool
    /// Whether the server has a token of this phone.
    public var registered: Bool
    /// Whether it is told of replies.
    public var replies: Bool
    /// Whether it is told of a persona who writes on her own.
    public var wakes: Bool

    public init(offered: Bool, registered: Bool, replies: Bool, wakes: Bool) {
        self.offered = offered
        self.registered = registered
        self.replies = replies
        self.wakes = wakes
    }
}

/// What the field `text` of a push says once it is decrypted. The push also has `chat`, the id of the chat.
public struct PushText: Codable, Hashable, Sendable {
    /// Who wrote, and where in a group chat.
    public var title: String
    /// The start of the words, without Markdown.
    public var body: String

    public init(title: String, body: String) {
        self.title = title
        self.body = body
    }
}

/// POST chats/{id}/react.
public struct React: Codable, Hashable, Sendable {
    /// The exchange whose reply is tagged; in a group chat the line of a persona.
    public var exchange: String
    /// One emoji, in place of the one before; null takes it back.
    public var emoji: String?

    public init(exchange: String, emoji: String? = nil) {
        self.exchange = exchange
        self.emoji = emoji
    }
}

/// POST chats/{id}/rollback and chats/{id}/regenerate.
public struct RollBack: Codable, Hashable, Sendable {
    /// For rollback the last exchange that stays; for regenerate the last exchange, whose reply is written anew.
    public var exchange: String

    public init(exchange: String) {
        self.exchange = exchange
    }
}

/// POST chats/{id}/say. There is a text, an image or a file.
public struct Say: Codable, Hashable, Sendable {
    /// The words, at most 20000 characters.
    public var text: String?
    /// The ids of uploaded images (POST jois/{id}/images of the core).
    public var images: [String]?
    /// The ids of uploads, at most 10.
    public var files: [String]?

    public init(text: String? = nil, images: [String]? = nil, files: [String]? = nil) {
        self.text = text
        self.images = images
        self.files = files
    }
}

/// What undo and rollback took back, or how much a rollback would.
public struct TakenBack: Codable, Hashable, Sendable {
    /// How many exchanges, or lines of a group chat.
    public var count: Int
    /// After undo: the user's words, to write them anew.
    public var text: String?

    public init(count: Int, text: String? = nil) {
        self.count = count
        self.text = text
    }
}

/// The event entries of a chat: what is stored now. It takes the place of the turn.
public struct TalkEntries: Codable, Hashable, Sendable {
    /// The turn that is over with it, null when none is.
    public var turn: String?
    /// The new bubbles; none when the turn was stopped, failed or she stayed silent.
    public var entries: [TalkEntry]

    public init(turn: String? = nil, entries: [TalkEntry]) {
        self.turn = turn
        self.entries = entries
    }
}

/// One bubble or note of a chat.
public struct TalkEntry: Codable, Hashable, Sendable {
    /// Its stable id. What the user said in a turn that still runs has the id of the turn.
    public var id: String
    /// The id that rollback, after and `before` take; what the user said and the reply to it share it. Null while the turn runs.
    public var exchange: String?
    /// user: the user's words; action: something the user did instead, told in text; persona: hers; note: a note of the server. In group chats also silent, joined, left, and invitation (name would like the persona named in text to come in): a client shows a kind it does not know as a note.
    public var kind: String
    /// Who said it.
    public var name: String?
    /// The id of the picture of who said it.
    public var picture: String?
    /// The words, in Markdown.
    public var text: String
    /// The ids of the images sent with it (GET images/{id} of the core).
    public var images: [String]
    /// The files sent or made with it.
    public var files: [TalkFile]
    /// When it was said.
    public var sentAt: Date?
    /// For an invitation: the user's answer, null while it waits.
    public var accepted: Bool?
    /// The emojis it is tagged with.
    public var reactions: [TalkReaction]?
    /// What a persona asks the user to do, under the words of the entry, which may be empty. It is open until the user says or does something: an entry of the kind user or action after it, or what is said in a turn that runs.
    public var request: TalkRequest?

    public init(id: String, exchange: String? = nil, kind: String, name: String? = nil, picture: String? = nil, text: String, images: [String], files: [TalkFile], sentAt: Date? = nil, accepted: Bool? = nil, reactions: [TalkReaction]? = nil, request: TalkRequest? = nil) {
        self.id = id
        self.exchange = exchange
        self.kind = kind
        self.name = name
        self.picture = picture
        self.text = text
        self.images = images
        self.files = files
        self.sentAt = sentAt
        self.accepted = accepted
        self.reactions = reactions
        self.request = request
    }
}

/// The event failed of a chat: a turn did not work out.
public struct TalkFailed: Codable, Hashable, Sendable {
    /// Why; null when it was stopped.
    public var message: String?
    /// The user's words when they are not in the chat, to put them back.
    public var text: String?

    public init(message: String? = nil, text: String? = nil) {
        self.message = message
        self.text = text
    }
}

/// A file of a chat.
public struct TalkFile: Codable, Hashable, Sendable {
    /// Its id, for GET chats/{id}/files/{file}.
    public var id: String
    /// Its name.
    public var name: String
    /// Whether it is a picture to show in the message, such as a photo a persona sent of herself.
    public var image: Bool?
    /// What a persona says in it, when it is a voice message to play in the message; null for any other file.
    public var voice: String?

    public init(id: String, name: String, image: Bool? = nil, voice: String? = nil) {
        self.id = id
        self.name = name
        self.image = image
        self.voice = voice
    }
}

/// GET chats/{id}/entries: a page of what was said.
public struct TalkPage: Codable, Hashable, Sendable {
    /// The chat.
    public var chat: Chat
    /// The bubbles, the oldest first.
    public var entries: [TalkEntry]
    /// Whether there are older ones: ask with `before` and the exchange of the first.
    public var more: Bool

    public init(chat: Chat, entries: [TalkEntry], more: Bool) {
        self.chat = chat
        self.entries = entries
        self.more = more
    }
}

/// An emoji a message is tagged with.
public struct TalkReaction: Codable, Hashable, Sendable {
    /// Who did it.
    public var name: String
    /// The emoji.
    public var emoji: String
    /// Whether it is the user's own.
    public var mine: Bool

    public init(name: String, emoji: String, mine: Bool) {
        self.name = name
        self.emoji = emoji
        self.mine = mine
    }
}

/// The event reactions of a chat: the emojis at an entry changed.
public struct TalkReactions: Codable, Hashable, Sendable {
    /// The id of the entry.
    public var entry: String
    /// All that it is tagged with now.
    public var reactions: [TalkReaction]

    public init(entry: String, reactions: [TalkReaction]) {
        self.entry = entry
        self.reactions = reactions
    }
}

/// Something a persona asks the user to do.
public struct TalkRequest: Codable, Hashable, Sendable {
    /// What is asked.
    public var text: String
    /// yes_no: answer takes it. text: the next message is the answer, and nothing else can be done before it. action: act takes the action; anything else said or done refuses it.
    public var answer: String
    /// For text: what the empty field says that the user writes into.
    public var field: String?
    /// For action: its id (Chat.actions). The chat may not have it any more.
    public var action: String?
    /// For action: its name, for the button.
    public var actionName: String?
    /// For action: what the fields for its arguments begin with, in their order; an empty one for nothing.
    public var values: [String]?

    public init(text: String, answer: String, field: String? = nil, action: String? = nil, actionName: String? = nil, values: [String]? = nil) {
        self.text = text
        self.answer = answer
        self.field = field
        self.action = action
        self.actionName = actionName
        self.values = values
    }
}

/// The event text of a chat: a piece of the reply.
public struct TalkText: Codable, Hashable, Sendable {
    /// The turn.
    public var turn: String
    /// The piece.
    public var delta: String

    public init(turn: String, delta: String) {
        self.turn = turn
        self.delta = delta
    }
}

/// The event typing of a chat: somebody has the word.
public struct Typing: Codable, Hashable, Sendable {
    /// Names the turn in the next events.
    public var turn: String
    /// Who it is.
    public var name: String
    /// The id of the picture.
    public var picture: String?
    /// What the user said or did for it, null when nothing.
    public var said: TalkEntry?
    /// What the user said or did after that, before anybody answered: all of it is answered together.
    public var more: [TalkEntry]?

    public init(turn: String, name: String, picture: String? = nil, said: TalkEntry? = nil, more: [TalkEntry]? = nil) {
        self.turn = turn
        self.name = name
        self.picture = picture
        self.said = said
        self.more = more
    }
}

/// POST uploads: a file that waits for its message, for an hour.
public struct Uploaded: Codable, Hashable, Sendable {
    /// The id to send with the message.
    public var id: String
    /// Its name.
    public var name: String
    /// Its size in bytes.
    public var size: Int

    public init(id: String, name: String, size: Int) {
        self.id = id
        self.name = name
        self.size = size
    }
}

/// The events animate (once) and stance (from now on).
public struct VideoAnimation: Codable, Hashable, Sendable {
    /// The id of the animation (GET jois/{id}/body lists them).
    public var animation: String?

    public init(animation: String? = nil) {
        self.animation = animation
    }
}

/// The event express: she makes a face for a while.
public struct VideoExpression: Codable, Hashable, Sendable {
    /// The expression, null to end it.
    public var expression: String?
    /// How strong, 0 to 1.
    public var weight: Double?
    /// For how long.
    public var seconds: Double?

    public init(expression: String? = nil, weight: Double? = nil, seconds: Double? = nil) {
        self.expression = expression
        self.weight = weight
        self.seconds = seconds
    }
}

/// The event face: how she looks by her mood.
public struct VideoFace: Codable, Hashable, Sendable {
    /// The expression, null for none.
    public var expression: String?
    /// How strong, 0 to 1.
    public var weight: Double?
    /// Where she looks.
    public var eyes: String?

    public init(expression: String? = nil, weight: Double? = nil, eyes: String? = nil) {
        self.expression = expression
        self.weight = weight
        self.eyes = eyes
    }
}

/// The event open, the first of GET chats/{id}/video.
public struct VideoOpen: Codable, Hashable, Sendable {
    /// Whether she has a voice.
    public var aloud: Bool
    /// The id of the animation she stands in, null for the default.
    public var stance: String?

    public init(aloud: Bool, stance: String? = nil) {
        self.aloud = aloud
        self.stance = stance
    }
}

/// The event voice: a piece of her speech, to be played after the ones before it.
public struct VideoVoice: Codable, Hashable, Sendable {
    /// Its type.
    public var mimeType: String
    /// The audio in Base64.
    public var data: String

    public init(mimeType: String, data: String) {
        self.mimeType = mimeType
        self.data = data
    }
}

/// When personas write on their own in a chat.
public struct WakeTimes: Codable, Hashable, Sendable {
    /// Whether they do.
    public var on: Bool
    /// The shortest wait, in minutes.
    public var shortest: Int
    /// The longest wait, in minutes.
    public var longest: Int
    /// When the quiet hours begin, in minutes since midnight.
    public var quietFrom: Int
    /// When they end; the same as quietFrom for none.
    public var quietTo: Int
    /// How often they write without an answer.
    public var most: Int
    /// The time zone of the quiet hours, such as Europe/Prague; null for that of the server.
    public var zone: String?

    public init(on: Bool, shortest: Int, longest: Int, quietFrom: Int, quietTo: Int, most: Int, zone: String? = nil) {
        self.on = on
        self.shortest = shortest
        self.longest = longest
        self.quietFrom = quietFrom
        self.quietTo = quietTo
        self.most = most
        self.zone = zone
    }
}
