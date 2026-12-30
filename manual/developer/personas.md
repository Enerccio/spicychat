# Groups, personas, chats and the wizards

## Entities

They are in `domain/model`, their tables in the migrations (`V1__spicychat.sql` and those after it). They point to the core's entities, never the other way.

| Entity | What it is |
|---|---|
| `PersonaGroup` | a node of the tree with its properties (`GroupField`) and the user's own ones |
| `PersonaCard` | one to one with a core `Joi`: who she is, her place, and her epoch (when her story began) |
| `UserProfile` | who the user is in a chat; one is preferred. `handle` (the column `name`) is for the pages and the API, `getName()` for everything a model reads |
| `PrivateChat` | one for each persona and profile, one to one with a core `Conversation`; `readAt` is what the unread count goes by |
| `PersonaLore` | one fact a persona made up about herself, with the message of the turn it was made in (none once the user changed it) and `since`, when it was written or changed |
| `PersonaTemplate`, `PersonaDraft` | the user's templates of the persona wizard, and the unfinished drafts of both wizards |

The core's name of a persona is her name; deleting her deletes the `Joi`, and the card returns with it from the trash. A group that is deleted while a card still names it counts as none.
`Ages.check` refuses an age under 18 in every service that stores one.

## What reaches the prompt

`PersonaGroupService.world(group)` gives the effective properties, each with the group it comes from: the nearest wins, `LORE` adds up from the outside in. `SpicyConversations.templateData` puts the card, the
world and the profile into `SpicyChatTemplateData`; `SpicyDefaults` has the master template that uses them. `CardTexts` puts the names in for `{{char}}` and `{{user}}`.

`GroupTemplates` is the core's `PromptInheritance`: the prompt templates of the groups, between those of the persona and of the user's settings. `PersonaGroup.templates` keeps them by the name of the template. `PersonaService.render(joi, ...)` and the
*Templates* tab of a persona follow the chain by themselves. Where there is no persona, `GroupTemplates.of(group, field)` gives the text for `PersonaService.render(joi, field, template, data)`: the wizards take the group of the draft, `GroupDirector` that of the chat.
`fields()` leaves out the prompts about a 3D model, which are rendered without a persona.

`ChatMediumService` says what a chat is in the story (`{{medium}}`). A choice is a key on the card, the group chat or the group (`medium`), resolved in that order up to the default. The built-in media are in
`SpicyDefaults.chatMedia`; the user's own and the default are attributes of the user's settings (`spicychat.media`, `spicychat.medium`). A member of a group chat gets the medium of the chat, never her own.

`AbilityService` says what a persona may do by herself. An `Ability` is a few functions of the core with a default; a new one is a constant and its texts. The choice is kept by its key on the card and the group (`abilities`, true or
false, missing for inherited), the user's defaults in the settings (`spicychat.abilities`). `SpicyConversations.withheld` gives the core the names of the functions she does not have. With them are those her body has nothing for: no outfits, no parts to switch, no second body. The core leaves them out, and her prompt then names no
outfits, parts or bodies to switch; `{{files}}` of the master prompt says whether she has files. In a group chat her own abilities count, as in private.

`Lore` keeps what she makes up. It offers `add_lore`, unless the ability `LORE` is withheld: the core leaves out only its own functions, so a tool provider of ours asks `SpicyConversations.withheld` itself. The fact is stored with
the message of her turn, after it is stored.

- **Settled** for a chat is what is older than the chat's snapshot of her other chats (`elsewhereAt`, renewed with a summary). It is `{{madeUp}}` in the master prompt, so it changes only when the cache is built anew anyway.
- **Fresh** is what came later from another chat or was changed by the user. It is told once behind the user's words (`SpicyPromptField.LORE_NOTE`, kept in `ChatMessage.addition`). In the chat it was made in, her own call is in the history.
- `PersonaLoreService.takeBack` deletes the facts of messages that are taken back, in private and group chats.
- `{{makesUp}}` says whether she has the function. Without it the facts stay in the prompt.

`Categories` offers `set_category` when the world of the chat has categories (`PersonaGroup.categories`, put together in `World.categories`). The master prompt has only their names (`{{categories}}`).

- The values are an attribute of the chat (`FillsCategories`: `PrivateChat` and `GroupMember`), written by `CategoryStore`. It is a list in the order of writing, the last of a category counts; so taking back a message
  (`CategoryValue.message`) brings the one before back.
- She is told of a value (`SpicyPromptField.CATEGORY_NOTE`, kept in `ChatMessage.addition`) when no message since the last summary has her call or a note with it. Otherwise her history says it already.
- Values from before the end of the last whole summary (not `Summary.partial`, so a day or more) are taken out at the next look, unless somebody wrote in the last 45 minutes (`Categories.REST`).

`Schedules` tells a persona of her week (`PersonaCard.schedule`, on with `scheduled`) and of the real time (`PersonaCard.timeZone`), after the words of the message (`SCHEDULE_NOTE`, `CLOCK_NOTE`), kept in `ChatMessage.addition`.

- `Timetable` has the entries and a zone: what is when, the check of an entry, and its text form, which the wizard writes. It needs no database.
- What is due follows from the time of the last message alone, so nothing is stored and a message that was taken back is told again. After `Categories.REST` a talk starts: the plan of the day. Within a talk: what begins in `Schedules.AHEAD`, what began, what is over.
- `Schedules.place` says what a starting talk makes of the category for where she is. `Categories` stores it as a value without a message, and shows it on the page before the first word. One who lives by a schedule and has no such
  category gets *Location*.
- `Schedules` is also the `MoodRules` of the core. `rollsAgain`: nobody talked with her for `MOOD_REST`, in any conversation, and her mood is not newer than the last message. `weights`: the moods of the entry that is going on (`ScheduleEntry.moods`,
  null for the usual ones). A mood that is gone is not rolled; when none is left, the usual weights count. The lines of the wizard have no moods, so `Timetable.withMoodsOf` keeps those of the entries they come from.
- The entries are kept in the time of `PersonaCard.scheduleZone` (null: the server's, `AppClock`). `PersonaCardService.save` moves them when `timeZone` is another, so the two are the same after it. `Schedules.written` gives them as the user reads them.
- `Schedules.now` is the line on her card: on the page, which asks again every 30 seconds while somebody looks at it (`BrowseView.showNow`), and in `PersonaTile.now` of the overview, which the app loads every minute while it shows the cards.
- The master prompt has `{{scheduled}}`, `{{realTime}}` and, only with a zone, `{{week}}`.

`NameTools` gives the functions of the extensions for names and places, through the platform's `ToolService`, to the wizards and to a persona with the ability `NAMES`. That ability has no function names of its own, as they are the
extensions'. A result longer than 6,000 characters is cut. The choice of the user is a `ToolSelection` in the settings (`spicychat.names`). The hints of the extensions go into the prompts as `{{names}}`.

A medium has a list of `ChatFeature`s: what can be done in its chats. The built-in ones have theirs in `SpicyDefaults`, the user's own keep the keys with their text. `ChatMediumService.has(conversation, feature)` answers for the
functions, the pages and the API. For a new feature add a constant, its text in `S_L`, and a tool provider that asks `has`. The functions of the features follow from the medium alone, never from the turn, for the prompt cache.

`Reactions` is the first feature. `ReactionTools` offers `react` (beside her words, no round after it) and `only_react` (ends the turn without words); both stay in the history.

- Her emoji on a message of the user is read from the calls of the exchange, so taking the exchange back takes it along.
- The user's emoji is an attribute of the exchange it stands at. She is told once, by a listener that adds the note (`SpicyPromptField.REACTION_NOTE`) behind the new message and keeps it in `ChatMessage.addition`.
  She has been told of what is older than her last stored turn; when that turn is taken back she is told anew.
- `ReactionAnswers` has her answer when the user writes nothing for `spicychat.reactions.answer-seconds` (a system property, 60 by default, 0 for never: the tests call `answer`). It waits in memory only, tries again while the chat is
  busy, and does nothing when `Reactions.untold` is empty, as it is after any turn of hers. In a private chat it is a turn with the event kind `reaction`, in a group `GroupTalk.answerReaction`: only she speaks, and not when the
  user wrote to anyone since. The text is `SpicyPromptField.REACTION_ANSWER`; the listener adds no note when the turn has it already.
- A group chat keeps them on its lines, see [group chats](group-chats.md).

- What she is told of a tag is the template `reactionNote`. It goes after the user's words and quotes the beginning of her message, cut between two characters as they are seen, never through an emoji.

`PhotoTools` is the second (`PHOTOS`): `send_photo`, offered when the server has a camera and her body a VRM model. `BodyCamera` of the core takes the photo, which becomes a file in her folder `/photos` and one of the files she made in the
turn (`MadeFiles`). A model that sees images gets it after the round, in a message with the role of the user, so `SpicyPromptField.PHOTO_NOTE` says in it that the photo is hers and shows her. `PhotoTools.descriptions` reads what she said is on it from the calls of a message, for the others in a group chat. Files that are pictures by their name are shown in the
message, on the pages and the phone (`TalkFile.image`).

The camera is `BodyCameraImpl`: it opens `joi-core/renderer/photo.html` in a Chromium without a window, started for each photo, with a server on the loopback address that gives the page her model and the clips and takes the picture.
`takePhoto` of `joi-model-viewer.js` moves her on without drawing, points the camera by where her bones are, and draws once. To have it on your machine:

```sh
(cd joi-core/renderer && npm install && npm run build:photo)
export JOI_PHOTO_PAGE=$PWD/joi-core/renderer/dist-photo
```

`JOI_BROWSER` names the browser; without it, it is Chrome.app on a Mac, else a Chromium on the PATH. `JOI_BROWSER_ARGS` are more arguments for it. The tests put a script in its place.

`VoiceTools` is the third (`VOICE`): `send_voice_message`, offered when she has a TTS model and an actor with a voice, and no video chat is open. It ends the turn (`endsTurn`), and the call is kept (`TurnProperties.keep`), so her history has the words.
`TtsService.speak` renders them in pieces of up to 400 characters, `ClipWriter` joins these, and `Ffmpeg` makes an MP3 of a WAV. The file is `/voice/voice-<random>`, one of the files she made in the turn. `VoiceTools.of` reads path and words from
the calls of a message, for the pages, the API (`TalkFile.voice`), a group chat and the notifications. A reply that repeats the spoken words is emptied before it is stored. `PrivateTalk` and `GroupTalkImpl` ask for turns without speech; only `VideoChats` turns it on, while a video chat is open. The page plays it with `VoiceMessage` and `spicy-voice-message.js`, which draws the loudness of the decoded audio as bars: the audio is loaded whole
when it comes into view, as browsers on an iPhone play a link only from a server that answers ranges.

`ProfilePhotoTools` offers `list_profile_photos` and `view_profile_photo` in private and group chats when the model of the turn is multimodal. A function's result is text only, so the photo follows in a message after the round
(`afterRound`, the core's `TOOL_IMAGES` template). It is not stored with the turn: she looks again when she wants to.

Memories carry the scope `profile:<uuid>` (`PrivateChatService.memoryScope`), so only those of the profile, and those with no scope, are recalled.

A first message is stored as a reply to an event of the kind `first-message`, so the model reads it as her own.

Group chats are in [group-chats.md](group-chats.md), with what a persona knows from her other chats.

## Saying more before the reply

`PrivateTalk` runs one loop for each conversation while something is to be answered. What is said meanwhile waits in it, `ChatService.withdraw` takes the running turn back, and the next turn has all of it: the texts joined in `ChatMessage.input`, and what the chat
shows in `ChatMessage.shown`, a list of `SaidPart` with the images and files of each. Without parts the input is shown. A turn whose reply was stored is not taken back, nor is one that would get more images than a message takes.

## Actions

A `ChatAction` is an extended attribute of `PersonaCard` and `PersonaGroup`. `Actions.offered` collects those of a chat, `Actions.perform` renders both templates with `ActionTemplateData`, and `PrivateTalk.act` or `GroupTalk.act` sends them:
the one for the model as the input, the other as a `SaidPart` with `action`, in a group chat as `GroupLine.shown`. `ActionsField` is the editor.
`ChatAction.getArguments` has the names of what the user is asked for. With one the templates know `{{arg}}`; with several the data is `ActionArgumentsTemplateData`, which has `{{arg1}}` and so on instead. `Actions.wrong` checks a template for the number of arguments.
An action stored with only `argument` asks for one thing without a name.

## Requests

A `PersonaRequest` is an extended attribute of `PersonaCard` and `PersonaGroup`, edited in `RequestsField`. `Requests` does the rest:

- **Her functions:** one for each request, `ask_user_` and its name in plain letters, with her values as arguments. A call ends the turn (`endsTurn`), with the words she wrote before it or without any. A second one in a turn fails. `{{requests}}` in the system prompt says whether she has any, for the line that tells her to use them.
- **Where it is kept:** the result of the call is `Requests.Asked` as JSON, the text as it is shown. So a request needs no storage, stays as it was when its setup changes, and goes with its message. `Requests.of(message)` reads it. `Requests.silent` says whether a turn has nothing to read.
- **Open** are the requests since the user last said or did something (`openIn`, `openAt`). Pages and the phone work that out from what they show; the server checks it again.
- **The answer** goes through `PrivateTalk` and `GroupTalk`: `say`, `act`, or `answer` for yes and no. The template `requestNote` tells what it means for each open request. It stands before the text in `ChatMessage.input`, with the words alone as a `SaidPart`,
  in a group chat in `GroupLine.note`.
- Only the first message after a request answers it: what is said before the reply is there gets no second note.

An action is found by its key, then by its name, so that a nearer action of the same name takes its place.

## Taking back

`PrivateChatService.undo` and `rollBackTo` use the core's `SummarizerService.takeBack(joi, first)`: it deletes the message and all after it (softly), the summaries that reach into their time, and the
memories made in them. It throws an `IllegalStateException` while she answers. Every open view of the chat hears of it through `ChatService.Feed.takenBack`. `ChatService.stop` ends a reply and stores what was shown.

`PrivateTalk.regenerate` takes the last exchange back and asks the same again. Images and files belong to a message and go with it, so copies of them are made first. The exchange then runs in the loop of the conversation, so what is said
meanwhile joins it; what she wrote on her own runs as an event before the loop. `GroupTalk.regenerate` takes the last line of a persona back with what followed it and gives her the word, in a round of one line. Both refuse any other
message than the last, so a second click changes nothing. The button is under every reply, and the styles show it at the last one (`spicy-talk-said`).

## Pages

`SpicyTabs` contributes them to the core's workspace, the dialog of a persona, and User Settings. `SpicyFeatures.hiddenTabs` hides the core's pages they replace.

- `PersonasPart`: a `TabDock` with `BrowseView` and a `ChatView` or `GroupChatView` per open chat. Its state has the layout, the open chats and the group.
  In a window narrower than 768 pixels (`fit`) the dock shows one tab maximized, the grid or a chat, whose head then has a button back (`TalkView.setOnBack`); the stored layout stays that of a wide window. The menu of the workspace and
  the tabs of a persona's dialog go behind a button there: `SideMenu` of the core.
- `TalkView`: what `ChatView` and `GroupChatView` have alike: the bubbles, the row to write in with its uploads, the panel in a `SplitLayout` whose position the browser keeps. In a narrow tab the panel lies over the chat.
- `ChatView`: follows the conversation through `ChatService.Feed` from its attach to its detach, and draws the pieces of a reply every 100 ms.
- `TextsPanel`: a settings tab with built-in and own texts, for the wizard's templates and the chat media.
- `SpicyJavascriptLibrary.pastePictures`: pasted pictures go to the `PictureField` or `PhotosField` of the dialog that has the focus, else the one under the pointer, else the first.
- `Picture`, `PictureField`, `PhotosField`: pictures are resources of the user (`PictureService`). An upload has no owner until the entity is saved and is swept after an hour without one.
  `PictureService.link` tells the watchers (`watch`) whose picture changed: the open chats put it in place (`Picture.replace`), and the streams of the phones get `reload`.
- `ModelPhotoDialog`: takes her picture from the core's `ModelViewer`, with a frame (`setCutout`), dragging that turns or moves (`setDragMoves`) and `shoot`, which uploads what is in the frame. Outfit and animation are only set in the viewer.
- A chat is narrow (`SpicyCssStyles.CHAT_NARROW`) by its measured width, not by a container query: in the engine of the iPhone, a scrolled area inside a container goes back to its top when something is added.
  `SpicyJavascriptLibrary.stayAtEnd` keeps a chat at its end while it grows or the keyboard opens, until the user scrolls up.
- `LoreField`: the list of her made up facts in her dialog. `CategoryValuesField`: how her categories stand, in the panel beside the chat. `ScheduleField`: her week with the moods of each time, in the time of her zone with that of the server below, and the zone.

A class that uses an injected service in its constructor needs `@Configurable(preConstruction = true)`.

## The wizards

`Wizard` has no UI in it: `PersonaWizard` and `GroupWizard` bring their fields, their system prompt and how a draft is filled and finished; `WizardBase` is the chat. `WizardDialog` is the page of both.

- A turn: `say`, `ask`, `write` or `rewrite` puts the message of the user into the draft and gives a `Request` of copies; `run` asks the model on another thread and tells each round to a listener; `take` puts the
  round into the draft on the page; `end` takes the message of the user back when nothing was answered.
- The functions `ask_user`, `write_fields`, for a group `write_property` and for a persona `read_persona` are only described to the model. `WizardBase` reads the calls itself, also those written as text (`WrittenCalls`), and answers what was
  written, locked or wrong (an age under 18). A turn ends when the model calls nothing, asks the user, or after twelve rounds. The functions of `NameTools` are run between the rounds, their results stay in the draft.
- **Prompt cache:** the system prompt and the functions are the same for every request of a draft. What the user changed or locked by hand goes into the new message (`SpicyPromptField.WIZARD_TURN`), which is
  stored as it was sent (`WizardMessage.sent`). `PersonaDraft.known` is what the model knows of the fields. The session is the kind of the wizard with the uuid of the draft.
- `PersonaDraft.modelUuid` is the 3D model chosen for a new persona: `PersonaWizardImpl` puts its description (`Appearance.of`) into the system prompt (`{{body}}`), and `finish` makes her first body of it.
- **The other personas** of the group stand in the system prompt (`{{others}}`) with age, start of the description and looks; beyond forty only with the name. `read_persona` gives the rest of one, from texts that were
  copied into the `Request` (`people`), as it runs on another thread.
- When the chat no longer fits, `PersonaDraft.since` moves on to where about half of the room is free, and the whole draft is told again.
- `PersonaDraft` holds the drafts of both (`kind`). Everything in it is an extended attribute. A property of a group the user or the model made up has the key `own:<name>`.
- `{{char}}` and `{{user}}` stay as they are in the prompts of the wizards (`WizardTemplateData`), since the model writes them into the fields.

`WizardField` is the list of the fields of a persona: a new one needs an entry there and a line in `fill` and `finish`. The fields of a group are those of `GroupField`; a new one needs a description in
`GroupWizardImpl`.
