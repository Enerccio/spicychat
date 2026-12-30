# SpicyChat: plan

A self-hosted web app and iOS app to chat with personas the user defines. Personas live in nested groups that describe their world. They chat in text, alone or
together, write on their own from time to time, and can appear in a video chat with a 3D body and a voice. It is an application on `joi-core`, as Joi is.

This file is the design and the source of truth. Statements about `joi-core` and Joi were checked against their sources on 2026-12-26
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
| Workspace and other files | the core, since phase 3 (3.4) | one workspace per profile, files with a message |
| Groups, persona card, user profiles | nobody | new (4.1 to 4.3) |
| Several conversations of one character, group chats | nobody: the core has exactly one conversation per character | core change (3.2) and new (4.4, 4.5) |
| Wake-ups | nobody (Joi's alerts are the assistant's and at fixed times) | new (4.6) |
| iOS app | Joi's app speaks the assistant's node WebSocket | shared Swift package (3.5), new app (4.10) |
| Push notifications | nobody (Joi has none) | new (4.7) |

## 2. Shape of the project

- **Repository:** Maven reactor `spicychat-parent`. Submodules `llm-vaadin-commons`, `llm-vaadin-commons-extensions`, `joi-core`, with `../` URLs as in Joi.
- **Modules:** `spicychat-server` (the WAR, with the JSON Schemas and `openapi-spicychat.yaml` of our calls), `spicychat-extensions`. `spicychat-ios` is built by `tools/build_ios.sh`.
- **Delivery:** a Docker image (`ghcr.io/enerccio/spicychat`, x86-64 with Blender and ARM without), made and tried by GitHub's workflows. It holds the extensions; the setting `SPICYCHAT_EXTENSIONS` says which to install.
- **Names:** package `com.github.enerccio.spicychat`, application id `spicychat`, data in `~/.spicychat` (`SPICYCHAT_DATA`).
- **Stack:** Joi's: Java 25, Vaadin Flow, Spring XML without Spring Boot, Hibernate, SQLite, Flyway.
- **Database:** `V1` starts from the core's `core-test-migration/V1__core.sql` plus our tables. The application is deployed on the user's server since 2026-12-26, so `V1` is
  frozen: every schema change is a new migration.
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

Done in phase 1. A character can have several conversations; without any she has one that needs no row, so Joi's data and calls stay valid.

- Core entity `Conversation` (its character, kind, created at). A nullable `conversation_id` on `ChatMessage` and `Summary`; null is the character's only conversation.
- `TurnInput` carries the conversation (`input.in(conversation)`). History, `coveredUpTo`, the summaries, `makeRoom`, `log` and `watch` work per conversation, and each has a cache session of its own.
- `Memory` stays with the character and has a `scope` (see 4.3): a conversation recalls the memories of its scope and those of none.
- Turns of one character run one at a time, over all her conversations.
- The extension point `ConversationContext` says, per conversation: the name behind `{{user}}`, the text about the user (`ChatTemplateData.profile`), whether she has a body, the scope of the memories,
  extra messages placed before the history (4.5), and when her story began (3.3).
- **Without a body** the functions of bodies, outfits, animations, stances and expressions are not offered (`TurnToolProvider.needsBody`). Gemma 4 31B calls them in about half of its replies even when the
  prompt tells it not to, and each such call costs a request more.
- `FeaturesProvider.keepsSentMessages`: a message stays in later prompts as it was sent (4.12).
- **When Joi takes this core,** it needs `notes/joi-V6__conversations.sql` as its next migration, `Conversation` in its `persistence.xml`, and the new extension points in its `manual/developer/core.md`.
  Joi's suite passes with these.

### 3.3 Story time

Done in phase 1. `SummaryDays`, `SummaryText`, `MessageStamps` and the list of her stances say a time through a `StoryClock`:

- `StoryClock.CALENDAR`: real dates, the default, for Joi.
- `RelativeClock`: counts from the day her story began. A moment is "Day 12, 14:20", a day "Day 12", a week "Days 8 to 14", a month "Days 1 to 30", a year "Days 1 to 360".
  Weeks, months and years are blocks of 7, 30 and 360 days. A day begins at her day boundary, and the hours before it read "Day 12, after midnight, 01:10".

Our stamp template uses `{{moment}}`, and our summary prompts ask for days of the story. The platform's `{{date}}`, `{{weekday}}` and `{{time}}` are always real: no default may use them, and a test renders
every default and looks for a real date. A template the user writes can still use them. Until `PersonaCard` has the epoch (4.2), a persona's story begins when she is made.

### 3.4 Workspace into the core

Done in phase 3. `JoiWorkspaceService`, the file functions (`WorkspaceTools`, order 200), the PDF reader, the limits and the files page are in the core.

- **A workspace per scope of memories,** so a persona has files of her own with each profile, as she has memories.
- A message carries sent files (`TurnInput.files`) and keeps what the turn made; taking it back deletes both.
- An application adds functions between the core's (`WorkspaceFunctions`), as Joi does for `offer_file` and `offer_file_to_clipboard`, which need nodes.
- **When Joi takes this core,** it needs `notes/joi-workspace.patch`: its own copies of the moved classes go, and its two functions become a `WorkspaceFunctions` bean. Joi's suite passes with it and its
  `ToolsGoldenTest` is unchanged. Its manual pages on tools and files need the new places.

### 3.5 Swift packages and the renderer page

Done in phase 7. `joi-core` has them, taken from Joi: `ios/` is the Swift package JoiKit (the core's protocol, pairing, HTTP and event streams, `.joim` / `.joia` readers, body view, speech player, image input),
`renderer/` the page that draws a body, without the Looking Glass. Our app uses both. Joi still has its own copies and would keep only its node connection and what the assistant needs. The core also takes
large bodies in calls of an application (`JoiApiRoute.Endpoint`).

## 4. The application

### 4.1 Groups

`PersonaGroup`: name, picture, parent, order, creation time. A tree; a move that would make a cycle is refused. A persona is in one group or in none.

- **Properties:** location, setting (world), period and calendar, tone, rules, relationships, plus the user's own name and text pairs.
- **Inheritance:** the nearest value wins, so an inner group overrides an outer one. *Lore* is the exception: it adds up from the outermost group inwards. The dialog shows
  the effective value and the group it comes from. The medium of its chats (4.13) is inherited the same way.
- **Prompt templates:** a group can have its own. An empty one is looked up along the chain: the persona, her group, the groups around it up to the outermost, the user's settings, the built-in text. The wizards use
  those of the group the draft goes into, and the question who speaks next in a group chat those of the group the chat is in. The descriptions of 3D models have none: a model belongs to the user.
- **Deleting** a group works as deleting a folder in Marginalia (`FolderActions`, `FolderService`): the dialog says what is in it, and its content moves to the group above (ungrouping, the default) or is
  deleted with it after a second question that counts it. An empty group asks only once.

### 4.2 Personas

`PersonaCard`, one to one with a core `Joi`: group, definition (who she is, how she talks), history, age, physical description, example lines, first message, picture,
talkativeness, medium (4.13), story epoch.

- The name, model, voice, moods, memories and 3D body are the core's.
- The prompt's look comes from the active 3D body when there is one, else from the physical description.
- **Ages are whole years, 18 or more,** checked in the service and not only in the form, for personas and user profiles alike.
- The master template is ours, in a `SpicyDefaults` subclass of `JoiDefaults`. Its variables must avoid the SillyTavern macro names the platform swallows (`persona`,
  `description`, `scenario`, `personality`, `date`...), so: `about`, `backstory`, `world`, `lore`, `examples`.
- Export and import of a persona as one file: later.

**The wizards.** There is one for a persona and one for a group (4.1). A wizard is a chat with the model, and the draft stands beside it. It takes after Marginalia's plot wizard (`PlotWizardDialog` of Arc
Outline: a chat with options beside it, and tools for what the model does).

1. **The start:** the group it goes into, for a persona the kind (a template), and whatever the user writes. *Ask me questions* and *Write the draft* are messages with one click.
2. **The chat:** the model talks, asks with `ask_user` (questions with answers to pick from, a free field and *You decide*), and fills the draft with `write_fields` as soon as it knows enough. For a group
   `write_property` makes, changes and removes the user's own properties.
3. **The draft:** every field can be edited, written again alone (with a wish: "more sarcastic") or locked. The model can't change a locked field. What the user changed or locked by hand is told to it with the
   next message.
4. **The others:** the persona wizard is told who lives in the same group already, and can read each of them with `read_persona`: so a new persona repeats none of them and can be tied to them.
5. **Create** makes the persona or the group. Nothing is stored in it before; the unfinished draft is kept with its chat, so it can be continued.

- **Fields:** for a persona definition, history, age, physical description, example lines, first message, talkativeness (mood and personality are lists of the core, chosen in her dialog). For a group the name
  and its properties; picture and medium are chosen in its dialog.
- **Rework:** both can be opened for something that exists, which changes with *Save*.
- **Templates:** the kinds of persona are a library in the settings with *New*, *Rename*, *Duplicate* and *Delete*, and some built-in ones. All prompts are `PromptField`s.
- **What the model reads:** for a persona the kind, the world of the group and the groups above it, the medium, and the personas already there; for a group the world around it, the groups beside it, and the
  personas in it. Not their chats.
- Nothing is parsed from prose. **An age under 18 is refused** with a message to the model, and again by the service.
- It runs on the user's chat model with a cache session of its own, streams, and can be stopped.
- **A chat that no longer fits the model** is sent from a later message on, with the whole draft told again. The page keeps all of it.
- Web only at first. The service has no UI in it, so the API can offer it to the phone later.

### 4.3 User profiles

`UserProfile`: handle (what the user sees in the app), name (what the personas are told, the handle when empty), picture, description, age, pronouns; several per user, one the default. Each conversation is bound to one profile, chosen when it is created, and
the binding does not change afterwards.

- A persona has **one private chat per profile**. To her, two profiles are two people.
- Memories carry the profile they were made with, and only those are recalled. The user can mark a memory as shared by all profiles.
- In a group chat a persona sees her private chat with **that chat's** profile only.
- **Profile photos:** a profile has up to 30 pictures, each with a description of the user. A persona has two functions for them, `list_profile_photos` (the descriptions, numbered) and `view_profile_photo` (one
  of them, shown to her in the next message). They are offered only when her model is multimodal, and then in every turn, also with no photos, so the functions stay the same. Tried with Gemma 4 31B: asked about
  a photo, it lists, looks and describes it.

### 4.4 Group chats

`GroupChat` (name, picture, profile, optional group, who chooses the speaker, the limit of lines, its model, its medium) with `GroupMember` (persona, present or not) and `GroupLine` (kind, who, text, images, files, time).
`GroupLine` is the one transcript the user sees. Who is there follows from its lines, so taking lines back also undoes a leaving.

Each member has her own core conversation derived from it. An exchange there is "what the others said since I last looked" as the input and her line as the response,
which is the shape the core already stores. So summaries, memories and the prompt work per persona without a second engine.

The world of a member is her own group's when it lies inside the chat's group, else the chat's group. A chat without a group leaves each in her own world.

**Who speaks.** A `GroupDirector` decides after each line:

1. whoever is addressed by name comes first (being only mentioned is not enough); several in one line of the user answer in turn;
2. the last speaker may have handed over with the function `pass_to(name)`;
3. otherwise code draws one, or nobody, by talkativeness and how long each has been silent. Somebody always answers the user;
4. limits stop endless talk: at most N lines between two of the user (default 4), and no persona twice in a row unless addressed.

**AI director, a setting of each group chat** (*Who speaks next*: rules, the default, or the model). It takes the place of step 3: a short request to the model of the chat with
the names, one line about each, and the last lines, answered with a name or nobody. An unusable answer falls back to the rules. It has a cache session of its own.

Compared on 2026-12-26 with Gemma 4 31B (4.12) in the same scenes: both read naturally, since most lines address someone, which step 1 settles. The model needs 1.4 to 4.4 s more for each line it is asked about. So
**the rules are the default**.

The user can press *Let them talk*, pick who speaks, stop the round, or write at any time: the line that is being written is dropped, and a new round begins with all the user said (4.10).

**Acting like people.** Functions offered in every group turn: `stay_silent`, `leave_chat(reason)`, `invite(name)` (asks the user). A persona may leave when the
conversation gives her a reason. The user can send her out and let her in. Joining and leaving are notes in the transcript, and every member is told. She sees nothing said
before she joined or after she left, and keeps her memories of the rest.

Gemma 4 often writes a call after its words as text instead of making it. The core reads the forms it uses (`WrittenCalls`), makes the call and keeps the text from the user.

### 4.5 What a persona's prompt contains

In this order, the most stable first, because the model server reuses a prompt only up to the first difference:

1. functions (the same in every turn of a chat kind);
2. system prompt: definition, history, world from her groups, the user's profile, important memories;
3. **other chats, a separate block:** in a group chat, her private chat with this profile (summaries, then the newest messages); in the private chat, the same of her group chats;
4. summaries of this conversation;
5. the messages no summary covers;
6. what is new: stamp, recalled memories, body state, the words.

In a group chat part 2 also has who else is or was in it, by age and looks only. Block 3 is cut to 20 % of the context and at most 6,000 tokens. It is a snapshot, renewed only when this conversation is summarized or
after 10 minutes of rest with news elsewhere, so it does not break the cache every turn; when something is taken back it is made again at once. The recalled memories and the body state of part 6 are stored with the message and shown the same in later prompts (4.12). The block says that it was said in private and the others do not know it; whether she brings it up is her choice.

### 4.6 Wake-ups

Per conversation, private or group: on or off, shortest and longest wait, quiet hours in real time, most unanswered messages in a row (default 2).

- The next time is random between the two limits, stored in a column, and rolled again after each message of the user.
- When it is due, a turn starts with the event `wake` from a template (how long it has been, whether the user has not answered). She may answer with `stay_silent`, which counts as unanswered.
- Off until the user turns it on with the bell of the chat; then 4 to 24 hours, quiet from 22 to 8 in the time zone of the browser. A time inside the quiet hours moves to the hour after them.
- The next time is stored before the turn starts, so a restart never sends twice. Wake-ups missed while the server was down become one.
- In a group chat the director picks who writes. The template tells her that the talk had ended, so that she begins a new one instead of answering its last lines.
- Tried on 2026-12-26 with Gemma 4 31B, with and without thinking: she writes to the user about what they talked of, and chooses `stay_silent` when the user asked for quiet, now and then also by herself.

### 4.7 Notifications

A message nobody is looking at raises the unread count, a browser notification when a page is open, and a push to the phones.

- **Browser:** for a persona who writes on her own, one who answers, or both, chosen in the user settings; a click opens the chat.
- **iOS push** goes from the server straight to Apple with an APNs key of the user's team. The user creates the key and enters it in the administration. No relay.
- The payload has the id of the chat and the unread count in the open. Who wrote and the start of the words are encrypted with a key the phone made (AES-256-GCM), and a notification service extension decrypts them. So
  Apple cannot read them, and the phone needs no connection to the server to show them.
- A push waits 4 seconds and is not sent when the message was seen by then. The phone chooses wake-ups, replies or both.
- Tokens are stored per paired device and dropped when Apple says they are gone.

### 4.8 Video chat

A button of a private chat with a persona that has a 3D body: the core's viewer fills the chat, the last words lie over it, her voice with lip sync.

- **Two sets of functions:** `play_animation`, `set_stance`, `end_stance` and `set_expression` are offered only while the video is open, and only then her prompt names them. Written, she has her clothes and
  her photos. Opening or closing the video makes the model read the whole prompt again, once.
- Our `CharacterStage` (`VideoChats`) sends animations and expressions to the chat she makes them in, and mood, stance and body changes to all of her open video chats.
- Replies are spoken in pieces, only while the video is open, wake-ups too. Writing to her or Stop cuts her off.
- The core's viewer only plays what it is told. What she plays while idle, talking or listening is decided by a director, and the only ones are Joi's `AvatarDirector` in the
  Java node and the Swift one in the iOS app. On the web ours (`BodyDirector`) runs on the server, in Java after the node's, and drives the viewer through Vaadin push.
- Without a voice it works silently. Without a 3D body the button is not offered.
- The user types, or talks on iOS with the microphone of the keyboard. A microphone on the web comes later. One body on screen; group video later.

### 4.9 Files

- Images go with a message as in the core. Files and images can be pasted into both kinds of chat, on the phone with *Paste* in the menu; pictures of personas, groups and profiles and profile photos can be pasted on the web.
- Any other file goes to the persona's workspace under `/inbox`, and the message names it. She has a workspace for each profile. In a group chat every member who hears of it gets a copy in her own.
- Files a persona makes are shown under her message to download. Undo and roll back delete sent and new files; one she only changed stays changed.

### 4.10 UI and API

- **Web, browsing:** a grid of tiles, one level of the group tree at a time, with a path above it to go back up, search and unread marks.
  - A **group** is a tile: its name, its uploaded icon, and buttons to edit, move and delete. A click opens it.
  - A **persona** or a **group chat** is a card as on a dating or social site: a large picture (uploaded, or taken from the 3D model in a window where the user chooses outfit, animation and frame), the name, the start of the bio, and the controls under it.
- **Web, chatting:** opening a card opens its chat as a tab of the platform's `TabDock`, so several chats can stand side by side. A side panel, as wide as the user drags it, has the persona, memories, summaries and files. The core's
  dialogs are used for body, voice, animations and AIs. `JoiChatsPart` is a tab of a dialog, so the chat view is ours.
- **iOS:** SwiftUI: the same groups and cards, without tabs side by side. A chat looks as in an ordinary chat app: the icon, then the bubble. Streaming, images and files, video chat, push. Personas are
  edited on the web at first.
- **While she thinks:** both show *Typing...* while the model reasons or its first words are awaited. The reasoning itself can be opened on the web only; the API does not send it to the phone.
- **Writing while she answers** (an idea of the user): a new message stops the reply that is on its way. Nothing of it is kept, also no memory or file made in it, and she is asked anew with both messages as one.
  A reply that is stored already stays, and the new message is a turn of its own.
- **Write it anew** (an idea of the user): the last reply is taken back and she is asked the same again, in private and group chats, on both. There is one reply at a time, the old one is not kept to compare.
- **Stop, undo, roll back,** on both. *Stop* ends the reply that is being written and keeps what was shown. *Undo* takes back the last exchange. *Roll back to here* takes back everything after a message;
  it says how many messages go, and they are deleted softly. The memories, summaries and stage events made from what is taken back go with it, so she does not remember it.
- **API:** the core's calls plus groups, personas, profiles, conversations, group chats, wake-ups, device tokens, and one server-sent event stream per user for new lines,
  typing and unread counts, one per open chat and one per open video chat; stop, undo and roll back of a conversation.

- **A changed picture** shows in the open chats at once, on the web and the iPhone.
- **Sounds on the iPhone:** the standard sounds for a sent and a received message in the open chat, a switch in the app's settings, on at first.

### 4.11 One model

The user picks one chat model in User Settings; a persona may have her own instead, and a group chat one for all in it (the same model set up without thinking, 4.12). Everything else (summaries, image descriptions) uses the same one. There is no
private and public pair and no privacy mode. A model that cannot see refuses images with a message.

### 4.12 The model server and its cache

As the cmptnode0 session read it from the configuration and logs on 2026-12-26:

- **One request at a time** for the whole server, and one live cache session. The others are files on the server's SSD, chosen by `X-Session-ID`: 20 per model name, shared by all applications,
  the least recently used goes first.
- **Changing the session** costs about 5 to 8 s with 28,000 tokens (Gemma 4 31B) and writes about 3 GB. Then only the new messages are read, about 1 to 4 s. Without a cache 25,000 tokens take 44 s.
- **The context** is 85,000 tokens, prompt and answer together.
- **Another model unloads this one,** and loading it again took about 32 s: a small second model for helper requests makes things slower.
- **A change near the end of an old prompt is dear.** With sliding window attention the server goes back to one of at most 4 checkpoints, and typically reads 8,000 to 10,000 tokens (about 20 s) again.

Measured on 2026-12-26 with `openai/unsloth|gemma-4-31b-it-Q4-MTP-MM`, three personas taking turns, prompts of about 10,000 tokens:

- **First line of a persona:** about 13 s to read the prompt.
- **Another persona's turn:** her saved session is used, 90 to 180 new tokens are read in about 1.2 s, and the switch itself takes about 3 s.
- **Thinking and writing** are the largest part: 7 to 11 s for 300 to 500 tokens, nearly all of it thinking. A whole line took about 16 s, 13 s from the same persona again.
- **The session id** may be any text; the platform sends 32 hex characters, which are used as they are. All applications share the ids.
- **A saved session is about 2.7 GB** already at 10,000 tokens, so a change of session writes about 3 GB whatever the length of the prompt.
- **With thinking** (prompts of about 5,000 tokens): 8 to 23 s for a line, and 12 to 23 s more for each question to the director. It chose as people would, also nobody at the end.
- **Video chat:** she plays an animation in nearly every reply. With thinking the reply takes 9 to 20 s and she sets an expression in most of them; without, 3 to 4 s and an expression only now and then.

What follows for us:

- A cache session per conversation of a persona (3.2). Summaries keep a session of their own, and no request goes without the header.
- **A sent message never changes afterwards.** Today `PayloadStep` adds recalled memories and the body state to the newest message only and leaves them out of the next prompt, which is
  the costly case above. With `keepsSentMessages`, which we switch on, they are kept with the message and repeated. Joi may want it too.
- **No thinking in group chats pays:** measured with real group chats (prompts of 4,000 to 5,000 tokens), a line took 4 to 11 s without thinking and 12 to 37 s with it, and was as natural. Thinking is part of how a
  model is set up, so a group chat can have a model of its own.
- The limit on lines between two of the user (4.4) also limits SSD writes: 100 changes of speaker are about 300 GB.

### 4.13 Chat media

What a chat is in the story: messages on the phone, a talk in person, a terminal, letters, radio, astral projection. The text of the medium goes into the system prompt, so a persona knows whether you are in the same
room. The built-in ones can be duplicated, and the user writes their own, in User Settings, which also has the default (phone).

The nearest choice wins: the persona (for her private chats) or the group chat, then the group it is in, then the groups around that, then the default. One that was deleted counts as no choice.
The persona wizard is told the medium too, so the first message and the example lines fit it. It is also told how the 3D body looks that the user chose for a new persona, or the active one of a persona who is reworked.

### 4.14 What a medium can do

An idea of the user. A medium also says which **features** its chats have, so a phone can do what a letter can't. The mapping, the reactions, the photos and the voice messages are built; the clips are still an idea.

- **The mapping:** the features are a fixed list in the code, each with its functions for the persona and its part of the page. A medium holds the keys of those it has; the built-in ones come with a sensible set,
  and the user ticks them for their own media. Kept with the medium as an extended attribute, so there is no migration and no table: only code can add a feature.
- **Prompt cache:** the functions of a chat follow from its medium, and those that move her body from whether the video is open (4.8), never from the turn. Changing the medium changes the prompt anyway.

| Feature | What it does | Built-in media |
|---|---|---|
| Reactions (built) | she tags a message with an emoji, instead of or beside an answer; the user can tag hers, and she is told with the next message, or answers it by herself when no message comes within a minute. In a group chat the personas tag each other's too, and all are told | phone |
| Photos (built) | she sends a photo of her 3D body: pose, expression, framing, in the outfit she wears | phone |
| Voice messages (built) | she sends an answer as sound, with the voice she has | phone, radio |
| Short clips | as a picture, but a few seconds of an animation | phone, later |

A tag of the user alone starts no turn: she answers when the user writes, or a wake-up tells her.

**Photos.** A wake-up has no page open, so the browser of the user can't draw them: the server does, for every photo, with a headless Chromium on the processor alone (SwiftShader) and the viewer of the core.
A photo of 768x1024 takes 4 to 5 seconds on an Apple M4, starting the browser included, and some 500 MB of memory while it runs; on the user's server it has to be measured.

- `BodyCamera` of the core runs one browser at a time, started for the photo and ended after it. Without the browser or the page it has no camera, and no function is offered.
- She chooses how much of her is on it, from where, a pose (one of her animations), an expression, and says what is on it. She wears what she wears.
- The photo is a file of hers in `/photos`: it stands under her message and goes with it. A model that sees images is shown it and told that it is she on it, and that the user did not send it; in a group chat the others are told what she said is on it.
- The image has the browser (about 250 MB, for x86-64 and ARM); `WITH_CAMERA=false` leaves it out.
- Open: a background that fits the scene, and the time of day in the light.

**Voice messages.** Her function `send_voice_message` takes the words; the server speaks them with her TTS model and voice actor, in the delivery of her mood.

- It is her whole answer and ends the turn. She is offered it when she has a voice and no video chat is open: there everything she says is heard. She chooses when: asked for one, or now and then.
- The audio is a file of hers in `/voice`, an MP3 where ffmpeg is there. Her words stay in her history with the call, and in a group chat the others are told them.
- The user hears it on the web and in the app, and can open the words as text. At most 1500 characters, about a minute and a half.
- What she writes is not spoken. Sound is made only for her voice messages and in the video chat.
- When the speech server fails, nothing is sent and she writes instead.

A clip of 4 seconds means 60 frames or more, joined by the ffmpeg that is in the image already: possible in the background, but not while the user waits.

### 4.15 Actions

An idea of the user: something to do in a chat instead of writing, such as *Tip*. Built.

- **An action** has a name, a template for what the chat shows ("You sent {{arg}} credits"), one for what the model is told word for word ("System message: User {{user}} sent you {{arg}} credits"), and a table of what it asks for: any number up to ten, each with a name, such as *Amount* and *Message* (an idea of the user).
- **Templates** know `{{arg}}` (also `{{args}}`) when one value is asked for, `{{arg1}}`, `{{arg2}}` and so on when there are several, `{{user}}`, `{{char}}`, `{{folder}}`, `{{medium}}` and the macros of the platform. What the user enters is put in as text, never read as a template.
- **Where:** any number on a persona and on a group. A private chat has the persona's and those of the groups she is in; a group chat those of its groups and of the personas who are there. Of two with one name the nearer counts.
- **In the chat** an action stands in the middle in a colour of its own, on the web and the phone. Undo puts nothing back into the field for it.
- Kept as extended attributes of the card and the group, so there is no migration.

### 4.16 What a persona may do

An idea of the user: functions that fit an assistant, such as switching bodies, do not fit every persona. Built.

- **Seven abilities,** each a few functions: read and write files, organize files, make up lore (4.17), look up names (4.18), change the mood, change clothes, switch bodies. Organizing files, looking up names and switching bodies are off until someone allows them.
- **Where:** a choice on the persona goes before those of the groups around her, the nearest first, then the user's default in User Settings. Kept as extended attributes, so there is no migration.
- What she may not do is neither offered nor named in her prompt. The choice changes seldom, so the prompt cache holds.

### 4.17 Lore she makes up

An idea of the user. Asked for the name of a parent, she makes one up; it holds from then on, and memories are not sure to be there when they are needed. Built.

- **She writes it down** with a function of its own, `add_lore`, one fact at a time. It goes into a list of its own beside the card. The user's own texts are never rewritten.
- **It holds in all her chats,** private and in groups, as it is about her.
- **Settled lore** stands in her system prompt. **Fresh lore** from another chat is told once with the new message, late in the prompt, so the cache holds. It becomes settled for a chat when the chat makes a summary or renews what
  she knows from elsewhere, as the cache is built anew then.
- **Undo, roll back and *Write it anew*** take back the lore of what they take back. A fact the user has changed is the user's and stays.
- **The user** sees the list at the persona and can change it or take out what does not fit. It is one more ability (4.16). Without it she writes nothing new, and what is there still holds.
- A table of its own (`V2__persona_lore.sql`), as it is looked up by persona and message. At most 100 facts of 400 characters.

### 4.18 Names and places

An idea of the user: models take the same few names again and again. Built.

- **The platform's extensions** `name-provider` (real names of about 100 countries), `name-generator` (new names after about 1,400 lists) and `place-provider` (real places) come with the image. `SPICYCHAT_EXTENSIONS` installs them.
- **The wizards** use whatever is installed. **A persona** only when she may: one more ability, off at first, as it adds functions to her prompt and a round to a reply.
- The user chooses the lists in User Settings; at first all count. A long result is cut, and the model is told to ask with a filter.

### 4.19 Categories a persona fills in

An idea of the user. A group defines categories, a name and what it is about, such as *Location: where you are right now*. Built.

- **Inherited** by the groups below; one of the same name replaces the outer one. A persona in no group with categories has none of it.
- **She fills one in** with `set_category` when it comes up, and again when it changes. It belongs to one chat, for each member in a group chat.
- **Never in the system prompt,** which has only the names of the categories. She knows a value from her own call in the history. When that was summarized during a talk, or the user changed the value, it is told once after the
  user's words. So the cache holds.
- **A night opens them again:** once the day is summarized as a whole and nobody wrote for 45 minutes. A summary during a talk, or after a pause on the same day, takes nothing.
- **Undo, roll back and *Write it anew*** bring back the value before. The user sees and changes the values in the panel beside the chat on the web.

### 4.20 Requests: what a persona asks of the user

An idea of the user, the reverse of the actions (4.15): "Send me 250$ in cash". Built.

- **Set up beside the actions,** on a persona or a group, with the same kind of texts; the values are written by the model as arguments of a function call. Inherited as actions are.
- **Three answers:** yes or no; something the user writes, where the field says what and the next message has to be it; an action of the chat, with her values filled in.
- **With words or without:** the call ends her turn. The request stands under her words, or alone.
- **Ignoring it** is possible except for an answer to write. The user writes or does something else, and the model is told that the action was refused, or the question not answered.
- **In a group chat** a request ends the round, the one who asked answers first, and all know what was asked and answered.
- The request is kept in her function call, so undo, roll back and *Write it anew* need nothing of their own, and there is no migration.

### 4.21 A weekly schedule and the real time

Two ideas of the user. Built.

- **The schedule** is an option of a persona: days and times of the week, what she does and where. Its times are those of her time zone, without one those of the server. Without a schedule she decides herself where she is, as before.
- **When a talk starts,** after 45 minutes of rest, where she is comes from the schedule: it fills the category for it (*Location*, *Place*, *Where* or *Whereabouts*; one who has none gets *Location*). What she or the
  user wrote since the entry began is newer and stays. When the entry is over and nothing is planned, the category is open again.
- **She is told after the user's words,** each once: what is still planned for the day when a talk starts, what begins within half an hour, what begins and what is over during a talk. During a talk she moves by herself, so
  she can play being on her way. The system prompt says only that there is a schedule, so the cache holds.
- **A time zone** is a second option. With it every message carries the real date and time there, and the times of the schedule are those of the zone: the editor moves them when the zone changes, stores them so, and shows the time of the server below. The days of the story still count (3.3).
- **Without a time zone she knows no weekdays,** so she knows only what is planned for the day. With one her system prompt has the whole week.
- **The persona wizard** writes the schedule as lines ("Mon-Fri 09:00-17:00 | Work | the archive"), only when the user wants one.
- **Her card** says what she does now and where, on the page and in the app. Nothing stands there when nothing is planned.
- **Moods** can be chosen for each entry: which ones can be rolled then, and with what weight. An entry without a choice leaves the moods as at any other time.
- **Her mood is rolled** with the first message of a day and with the first one after two hours in which nobody talked with her in any chat, by what she does then. During a talk it stays, also when something begins. One the
  user chose since the last talk stays too. This is the core's `MoodRules`; Joi keeps one roll a day.
- In a group chat the same holds for each member. No migration: attributes of the persona.

## 5. Phases

Each ends with tests, its manual page and something to try.

| # | Phase | Done when |
|---|---|---|
| 0 (done) | **Skeleton:** repository, submodules, shell, database, `SpicyDefaults`, `CoreFeatures` (3.1) | login, add an AI, chat with one character; no privacy anywhere; Joi's tests pass |
| 1 (done) | **Core conversations and story time** (3.2, 3.3) | one character has two conversations with separate summaries and cache sessions; "Day N" everywhere; three characters taking turns are measured on the real server; Joi's tests pass with its migration |
| 2 (done) | **Groups, personas and their wizard, profiles, chat view** (4.1 to 4.3, 4.10) | nested groups shape the prompt; the same persona knows two profiles apart; two chats are open side by side; a rolled back exchange is forgotten; the wizard makes a persona from an idea and a few answers |
| 3 (done) | **Files and workspace** (3.4, 4.9) | she reads a sent PDF or text file and writes one back |
| 4 (done) | **Group chats** (4.4, 4.5) | three personas talk with the user; one leaves by herself; one uses what she knows from her private chat; rules and AI director are compared on the real server |
| 5 (done) | **Wake-ups and web notifications** (4.6, 4.7) | a persona writes first within the limits, survives a restart, stays quiet at night |
| 6 (done) | **Video chat on the web** (4.8) | body, voice, lip sync and expressions in a private chat |
| 7 (done, but for a real phone) | **iOS app and push** (3.5, 4.7, 4.10) | a wake-up reaches a locked phone and opens the right chat |
| 8 (done, but for the published image) | **Packaging:** Docker image, workflows, manual | installed from the image by following the manual |

Phase 1 comes before any UI because every screen and table depends on it. Phases 3, 5 and 6 are independent of each other after phase 2 (group wake-ups need phase 4).

### Still to be tested

Take a line out when it is done.

With the real model (the server's GPU must be free):

- **The voice of the video chat:** how long until the first piece comes from the real speech server. `/v1/audio/speech` of the model server answered every request with an error 500 on 2026-12-26.

By hand:

- **The published image:** installing it on the server by `manual/user/server.md`, behind the reverse proxy, and converting a 3D model in it (x86-64). Only an ARM image was built and tried by hand.
- **Photos on the server:** does the browser of the image draw there, how long does a photo take, and is the memory enough? Only tried on a Mac, with its Chrome.
- **Updating from the administration** (`tools/update-watcher`, taken from Joi) on the server.
- **Video chat in a real browser,** with sound: does the mouth fit what is heard, also with Bluetooth headphones, and does it run smoothly in Chrome, Safari and Firefox? Only tried in the browser of the app, with a fake speech server.
- **A real browser notification,** in Chrome, Safari and Firefox: register the browser, look at another window, click it. Only tried with a stand-in for the browser's `Notification`.
- **A push on a real, locked phone,** from a wake-up: does the name with the words appear (the extension decrypts them), and does a tap open the chat? Needs the APNs key in the administration and the app signed by its team
  (`tools/build_ios.sh --device`). Only tried in the Simulator, which does not run the extension, with a stand-in for Apple's server.
- **The app on a real phone:** the camera with the QR code, a photo in a message, her voice with the phone on silent and with headphones, how smoothly she moves.
- **Group chats in the app:** an invitation, *Who is here* and *Let them talk*.

## 6. Risks

- **Phase 1 is the largest risk.** `ChatServiceImpl` and `SummarizerServiceImpl` are over 1,100 lines each and keyed by `Joi`. Joi's suite is the safety net.
- **Cost of group chats:** 4 to 11 s for a line without thinking (4.12). Longer prompts make the first read and the switches dearer.
- **Personas speaking for each other:** models tend to write the next speaker's line too. The reply is cut at a line that starts with another member's name.
- **Push** needs the user's APNs key and a real phone for the last test.

## 7. Decisions to confirm

Taken as written above unless changed:

1. **Story time starts with the outermost group.** Its creation is Day 1 for every persona in it, so they agree on the day; a persona in no group counts from her own creation. The
   epoch is stored on the persona, and moving her asks whether to take the new world's.
2. **One private chat per persona and profile** (4.3), not many parallel ones.
3. **Story days pass at the speed of real days.** Skipping time ("three weeks later") could come later as an offset on the epoch.
4. **Web microphone and group video** are left out of the first version.
