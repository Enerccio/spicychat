# SpicyChat: plan

A self-hosted web app and iOS app to chat with personas the user defines. Personas live in nested groups that describe their world. They chat in text, alone or
together, write on their own from time to time, and can appear in a video chat with a 3D body and a voice. It is an application on `joi-core`, as Joi is.

This file is the design and the source of truth until the code exists. Statements about `joi-core` and Joi were checked against their sources on 2026-12-26
(`joi-core` e841887).

## 1. What we get and what we build

| Feature | Comes from | Work here |
|---|---|---|
| Login, users, AI providers, usage, GPU locks, trash, backup | platform `llm-vaadin-commons` | wiring |
| Anthropic, Gemini, Grok, prompt history | `llm-vaadin-commons-extensions` | wiring |
| Character, chat turn, prompts, memories, moods | `joi-core` | defaults of our own, features switched off (3.1) |
| Bodies, outfits, animations, voices, viewer, lip sync | `joi-core` | the video chat screen (4.8) |
| Summaries | `joi-core` | relative time and one set per conversation (3.2, 3.3) |
| Images in messages | `joi-core` | none |
| Workspace and other files | **Joi's assistant** (`joi-server`), not the core | move to the core (3.4) |
| Groups, persona card, user profiles | nobody | new (4.1 to 4.3) |
| Several conversations of one character, group chats | nobody: the core has exactly one conversation per character | core change (3.2) and new (4.4, 4.5) |
| Wake-ups | nobody (Joi's alerts are the assistant's and at fixed times) | new (4.6) |
| iOS app | Joi's app speaks the assistant's node WebSocket | shared Swift packages (3.5), new app (4.9) |
| Push notifications | nobody (Joi has none) | new (4.7) |

## 2. Shape of the project

- **Repository:** Maven reactor `spicychat-parent`. Submodules `llm-vaadin-commons`, `llm-vaadin-commons-extensions`, `joi-core`, with `../` URLs as in Joi.
- **Modules:** `spicychat-protocol` (JSON Schemas and `openapi.yaml`, taking the core's calls by `$ref`), `spicychat-server` (the WAR), `spicychat-ios` (profile `ios`).
- **Names:** package `com.github.enerccio.spicychat`, application id `spicychat`, data in `~/.spicychat` (`SPICYCHAT_DATA`).
- **Stack:** Joi's: Java 25, Vaadin Flow, Spring XML without Spring Boot, Hibernate, SQLite, Flyway.
- **Database:** `V1` starts from the core's `core-test-migration/V1__core.sql` plus our tables. Every schema change edits `V1` until the application is deployed on the server; then it is
  frozen and changes are new migrations. A development database made before a change is made anew.
- **Our entities point to the core's, never the other way.** A persona is a core `Joi` with a `PersonaCard` of ours beside it.

## 3. Changes in the shared libraries

Each is a commit in `joi-core` with tests. Joi must behave as before: its `ToolsGoldenTest` stays unchanged. When an entity changes, Joi needs a migration too, and
`CoreSchemaTest` writes the test schema again.

### 3.1 Features an application can switch off

Privacy mode is wired into the core: the bean `PrivacyTools` offers `set_privacy_mode` in every turn, and the settings, the About tab, the Chats tab, memories and
summaries show its fields. The bean `CoreFeatures` (default: everything on, as Joi has it) asks the application's `FeaturesProvider` about two switches:

- **`privacy` off:** no function, no fields, no private texts; `PrivacyService.set` refuses.
- **`singleModel` on:** the UI shows one model. The core's roles stay inside and all fall back to the chat model, as they do today when they are empty.

### 3.2 Conversations

Today `ChatMessage` and `Summary` belong to a `Joi` and nothing else, and turns, history, summaries and the feed are asked for by `Joi`.

- New core entity `Conversation` (its character, kind, created at). A nullable `conversation_id` on `ChatMessage` and `Summary`; null is the character's only
  conversation, so Joi's data and calls stay valid.
- `TurnInput` carries the conversation. History, `coveredUpTo`, `SummaryPlan`, `makeRoom`, `log` and `watch` work per conversation.
- `Memory` stays with the character and gets a scope (see 4.3).
- Turns of one character still run one at a time, over all her conversations.
- A conversation says which functions it offers, the same in all its turns: one without a body leaves out bodies, outfits, animations, stances and expressions. Gemma 4 31B calls them in about half of
  its replies even when the prompt tells it not to, and each such call costs a request more.
- An extension point `ConversationContext` supplies, per turn: the name behind `{{user}}`, the text about the user (`ChatTemplateData.profile` exists for it) and
  extra blocks of messages placed before the history (4.5).

### 3.3 Story time

`SummaryDays`, `SummaryText` and `MessageStamps` write real dates ("Monday, November 17, 2026"). Put an interface `StoryClock` behind them:

- `CalendarClock`: today's behaviour, the default, for Joi.
- `RelativeClock`: counts from an epoch. A moment is "Day 12, 14:20", a day "Day 12", a week "Days 8 to 14", a month "Days 1 to 30", a year "Days 1 to 360".
  Weeks, months and years are blocks of 7, 30 and 360 days from the epoch.

The roll-up rules of `SummaryPlan` do not change. The summary prompts and the stamp template get defaults that forbid real dates. The platform's `{{date}}`,
`{{weekday}}` and `{{time}}` macros must not leak the real date into our templates: a test renders every default and looks for it.

### 3.4 Workspace into the core

Move `JoiWorkspaceService` and the file functions of `WorkspaceTools` from `joi-server` to `joi-core`, with their limits. Joi keeps `offer_file` and
`offer_file_to_clipboard`, which need nodes. The order number 200 and the function texts stay the same.

### 3.5 Swift packages and the renderer page

The renderer page (`joi-node/src/main/renderer`) and the reusable Swift (pairing, HTTP, `.joim` / `.joia` readers, body view, speech player, image input, dictation)
are in Joi's repository. Move them to `joi-core` (`ios/`, `renderer/`) and let both apps use them. Joi keeps its node connection.

## 4. The application

### 4.1 Groups

`PersonaGroup`: name, picture, parent, order, creation time. A tree; a move that would make a cycle is refused. A persona is in one group or in none.

- **Properties:** location, setting (world), period and calendar, tone, rules, relationships, plus the user's own name and text pairs.
- **Inheritance:** the nearest value wins, so an inner group overrides an outer one. *Lore* is the exception: it adds up from the outermost group inwards. The dialog shows
  the effective value and the group it comes from.
- **Deleting** a group works as deleting a folder in Marginalia (`FolderActions`, `FolderService`): the dialog says what is in it, and its content moves to the group above (ungrouping, the default) or is
  deleted with it after a second question that counts it. An empty group asks only once.

### 4.2 Personas

`PersonaCard`, one to one with a core `Joi`: group, definition (who she is, how she talks), history, age, physical description, example lines, first message, picture,
talkativeness, story epoch, wake-up settings.

- The name, model, voice, moods, memories and 3D body are the core's.
- The prompt's look comes from the active 3D body when there is one, else from the physical description.
- **Ages are whole years, 18 or more,** checked in the service and not only in the form, for personas and user profiles alike.
- The master template is ours, in a `SpicyDefaults` subclass of `JoiDefaults`. Its variables must avoid the SillyTavern macro names the platform swallows (`persona`,
  `description`, `scenario`, `personality`, `date`...), so: `about`, `backstory`, `world`, `lore`, `examples`.
- Export and import of a persona as one file: later.

### 4.3 User profiles

`UserProfile`: name, picture, description, age, pronouns; several per user, one the default. Each conversation is bound to one profile, chosen when it is created, and
the binding does not change afterwards.

- A persona has **one private chat per profile**. To her, two profiles are two people.
- Memories carry the profile they were made with, and only those are recalled. The user can mark a memory as shared by all profiles.
- In a group chat a persona sees her private chat with **that chat's** profile only.

### 4.4 Group chats

`GroupChat` (name, picture, profile, optional group whose setting it takes) with `Member` (persona, joined, left, how) and `GroupLine` (author, text, images, time).
`GroupLine` is the one transcript the user sees.

Each member has her own core conversation derived from it. An exchange there is "what the others said since I last looked" as the input and her line as the response,
which is the shape the core already stores. So summaries, memories and the prompt work per persona without a second engine. Editing or deleting a line renders the
inputs that hold it again.

**Who speaks.** A `GroupDirector` decides after each line:

1. someone addressed by name comes first;
2. otherwise the last speaker may have handed over with the function `pass_to(name)`, whose result needs no further round;
3. otherwise code draws one, or nobody, by talkativeness and how long each has been silent. On a tie the persona whose cache is live goes first;
4. limits stop endless talk: at most N lines between two of the user (default 4), and no persona twice in a row unless addressed.

A persona may write several messages in one turn, as people do, which also saves changes of the cache session (4.12).

**AI director, a setting of each group chat** (*Who speaks next*: rules, the default, or AI director). It takes the place of steps 2 and 3: a short structured request to the same model with
the names, one line about each, and the last lines, answered with a name or nobody. An unusable answer falls back to the rules. It has a cache session of its own, so on the local model it costs a
change of session before a line. Phase 4 compares both on the real server, in time and in how natural the talk is, before the default is settled.

The user can press *Let them talk*, pick who speaks, or write at any time, which stops the round after the current line.

**Acting like people.** Functions offered in every group turn: `stay_silent`, `leave_chat(reason)`, `invite(name)` (asks the user). A persona may leave when the
conversation gives her a reason. The user can remove and invite her. Joining and leaving are notes in the transcript, and every member is told. She sees nothing said
before she joined or after she left, and keeps her memories of the rest.

### 4.5 What a persona's prompt contains

In this order, the most stable first, because the model server reuses a prompt only up to the first difference:

1. functions (the same in every turn of a chat kind);
2. system prompt: definition, history, world from her groups, the user's profile, important memories;
3. **other chats, a separate block:** in a group chat, her private chat with this profile (summaries, then the newest messages); in the private chat, summaries of her group chats;
4. summaries of this conversation;
5. the messages no summary covers;
6. what is new: stamp, recalled memories, body state, the words.

Block 3 is cut to a share of the context (default 20 %). It is taken as a snapshot and renewed only when this conversation is summarized or after a pause, so it does not break the
cache every turn. The recalled memories and the body state of part 6 are stored with the message and shown the same in later prompts (4.12). The block says that it was said in private and the others do not know it; whether she brings it up is her choice.

### 4.6 Wake-ups

Per conversation, private or group: on or off, shortest and longest wait, quiet hours in real time, most unanswered messages in a row (default 2).

- The next time is random between the two limits, stored in a column, and rolled again after each message of the user.
- When it is due, a turn starts with the event `wake` from a template (how long it has been in story time, what was open). She may answer with `stay_silent`.
- The next time is stored before the turn starts, so a restart never sends twice. Wake-ups missed while the server was down become one.
- In a group chat the director picks who writes.

### 4.7 Notifications

A message nobody is looking at raises the unread count, a browser notification when a page is open, and a push to the phones.

- **iOS push** goes from the server straight to Apple with an APNs key of the user's team. The user creates the key and enters it in the administration. No relay.
- The payload carries only the persona's name and ids. A notification service extension fetches the text from the server, so the words do not pass through Apple.
- Tokens are stored per paired device and dropped when Apple says they are gone.

### 4.8 Video chat

A screen for a private chat with a persona that has a 3D body: the core's viewer full size, the chat over it, her voice with lip sync.

- Our `CharacterStage` sends animations, expressions, mood and body changes to the open video chats.
- The core's viewer only plays what it is told. What she plays while idle, talking or listening is decided by a director, and the only ones are Joi's `AvatarDirector` in the
  Java node and the Swift one in the iOS app. On the web ours runs on the server, in Java after the node's, and drives the viewer through Vaadin push.
- Without a voice it works silently. Without a 3D body the button is not offered.
- The user types, or talks on iOS with on-device dictation. A microphone on the web comes later. One body on screen; group video later.

### 4.9 Files

- Images go with a message as in the core.
- Any other file goes to the persona's workspace under `/inbox`, and the message names it. In a group chat it goes to a folder of the chat that all present members can read.
- Files a persona makes are shown under her message to download.

### 4.10 UI and API

- **Web, browsing:** a grid of tiles, one level of the group tree at a time, with a path above it to go back up, search and unread marks.
  - A **group** is a tile: its name, its uploaded icon, and buttons to edit, move and delete. A click opens it.
  - A **persona** or a **group chat** is a card as on a dating or social site: a large picture (uploaded, or taken from the 3D model), the name, the start of the bio, and the controls under it.
- **Web, chatting:** opening a card opens its chat as a tab of the platform's `TabDock`, so several chats can stand side by side. A side panel has the persona, memories, summaries and files. The core's
  dialogs are used for body, voice, animations and AIs. `JoiChatsPart` is a tab of a dialog, so the chat view is ours.
- **iOS:** SwiftUI: the same groups and cards, without tabs side by side. A chat looks as in an ordinary chat app: the icon, then the bubble. Streaming, images and files, video chat, push. Personas are
  edited on the web at first.
- **While she thinks:** both show *Typing...* while the model reasons or its first words are awaited. The reasoning itself can be opened on the web only; the API does not send it to the phone.
- **Stop, undo, roll back,** on both. *Stop* ends the reply that is being written and keeps what was shown. *Undo* takes back the last exchange. *Roll back to here* takes back everything after a message;
  it says how many messages go, and they are deleted softly. The memories, summaries and stage events made from what is taken back go with it, so she does not remember it.
- **API:** the core's calls plus groups, personas, profiles, conversations, group chats, wake-ups, device tokens, and one server-sent event stream per user for new lines,
  typing, unread counts and stage events; stop, undo and roll back of a conversation.

### 4.11 One model

The user picks one chat model in User Settings; a persona may have her own instead. Everything else (summaries, image descriptions) uses the same one. There is no
private and public pair and no privacy mode. A model that cannot see refuses images with a message.

### 4.12 The model server and its cache

As the cmptnode0 session read it from the configuration and logs on 2026-12-26:

- **One request at a time** for the whole server, and one live cache session. The others are files on the server's SSD, chosen by `X-Session-ID`: 20 per model name, shared by all applications,
  the least recently used goes first.
- **Changing the session** costs about 5 to 8 s with 28,000 tokens (Gemma 4 31B) and writes about 3 GB. Then only the new messages are read, about 1 to 4 s. Without a cache 25,000 tokens take 44 s.
- **The context** is 85,000 tokens, prompt and answer together.
- **Another model unloads this one,** and loading it again took about 32 s: a small second model for helper requests makes things slower.
- **A change near the end of an old prompt is dear.** With sliding window attention the server goes back to one of at most 4 checkpoints, and typically reads 8,000 to 10,000 tokens (about 20 s) again.

What follows for us:

- A cache session per conversation of a persona: the scope of `JoiInference` gets the conversation (3.2). Summaries keep a session of their own, and no request goes without the header.
- **A sent message never changes afterwards.** Today `PayloadStep` adds recalled memories and the body state to the newest message only and leaves them out of the next prompt, which is
  the costly case above. The core gets an option to store the message as it was sent. Joi may want it too.
- A group turn should take about 6 to 12 s before the first word on this server (calculated from the numbers above). The UI shows who is about to write.
- The limit on lines between two of the user (4.4) also limits SSD writes: 100 changes of speaker are about 300 GB.

## 5. Phases

Each ends with tests, its manual page and something to try.

| # | Phase | Done when |
|---|---|---|
| 0 (done) | **Skeleton:** repository, submodules, shell, database, `SpicyDefaults`, `CoreFeatures` (3.1) | login, add an AI, chat with one character; no privacy anywhere; Joi's tests pass |
| 1 | **Core conversations and story time** (3.2, 3.3) | one character has two conversations with separate summaries and cache sessions; "Day N" everywhere; three characters taking turns are measured on the real server; Joi's tests pass with its migration |
| 2 | **Groups, personas, profiles, chat view** (4.1 to 4.3, 4.10) | nested groups shape the prompt; the same persona knows two profiles apart; two chats are open side by side; a rolled back exchange is forgotten |
| 3 | **Files and workspace** (3.4, 4.9) | she reads a sent PDF or text file and writes one back |
| 4 | **Group chats** (4.4, 4.5) | three personas talk with the user; one leaves by herself; one uses what she knows from her private chat; rules and AI director are compared on the real server |
| 5 | **Wake-ups and web notifications** (4.6) | a persona writes first within the limits, survives a restart, stays quiet at night |
| 6 | **Video chat on the web** (4.8) | body, voice, lip sync and expressions in a private chat |
| 7 | **iOS app and push** (3.5, 4.7, 4.9) | a wake-up reaches a locked phone and opens the right chat |
| 8 | **Packaging:** Docker image, workflows, manual | installed from the image by following the manual |

Phase 1 comes before any UI because every screen and table depends on it. Phases 3, 5 and 6 are independent of each other after phase 2 (group wake-ups need phase 4).

## 6. Risks

- **Phase 1 is the largest risk.** `ChatServiceImpl` and `SummarizerServiceImpl` are over 1,100 lines each and keyed by `Joi`. Joi's suite is the safety net.
- **Cost of group chats:** every change of speaker changes the cache session (4.12). Measure three personas with prompts of real length at the end of phase 1, before any group UI: time to
  the first word and tokens read again.
- **Personas speaking for each other:** models tend to write the next speaker's line too. Cut the reply at a line that starts with another member's name, and test it with the real model.
- **Push** needs the user's APNs key and a real phone for the last test.

## 7. Decisions to confirm

Taken as written above unless changed:

1. **Story time starts with the outermost group.** Its creation is Day 1 for every persona in it, so they agree on the day; a persona in no group counts from her own creation. The
   epoch is stored on the persona, and moving her asks whether to take the new world's.
2. **One private chat per persona and profile** (4.3), not many parallel ones.
3. **Story days pass at the speed of real days.** Skipping time ("three weeks later") could come later as an offset on the epoch.
4. **Web microphone and group video** are left out of the first version.
