# Groups, personas, chats and the wizards

## Entities

They are in `domain/model`, their tables in `V1__spicychat.sql`. They point to the core's entities, never the other way.

| Entity | What it is |
|---|---|
| `PersonaGroup` | a node of the tree with its properties (`GroupField`) and the user's own ones |
| `PersonaCard` | one to one with a core `Joi`: who she is, her place, and her epoch (when her story began) |
| `UserProfile` | who the user is in a chat; one is preferred. `handle` (the column `name`) is for the pages and the API, `getName()` for everything a model reads |
| `PrivateChat` | one for each persona and profile, one to one with a core `Conversation`; `readAt` is what the unread count goes by |
| `PersonaTemplate`, `PersonaDraft` | the user's templates of the persona wizard, and the unfinished drafts of both wizards |

The core's name of a persona is her name; deleting her deletes the `Joi`, and the card returns with it from the trash. A group that is deleted while a card still names it counts as none.
`Ages.check` refuses an age under 18 in every service that stores one.

## What reaches the prompt

`PersonaGroupService.world(group)` gives the effective properties, each with the group it comes from: the nearest wins, `LORE` adds up from the outside in. `SpicyConversations.templateData` puts the card, the
world and the profile into `SpicyChatTemplateData`; `SpicyDefaults` has the master template that uses them. `CardTexts` puts the names in for `{{char}}` and `{{user}}`.

`ChatMediumService` says what a chat is in the story (`{{medium}}`). A choice is a key on the card, the group chat or the group (`medium`), resolved in that order up to the default. The built-in media are in
`SpicyDefaults.chatMedia`; the user's own and the default are attributes of the user's settings (`spicychat.media`, `spicychat.medium`). A member of a group chat gets the medium of the chat, never her own.

`ProfilePhotoTools` offers `list_profile_photos` and `view_profile_photo` in private and group chats when the model of the turn is multimodal. A function's result is text only, so the photo follows in a message after the round
(`afterRound`, the core's `TOOL_IMAGES` template). It is not stored with the turn: she looks again when she wants to.

Memories carry the scope `profile:<uuid>` (`PrivateChatService.memoryScope`), so only those of the profile, and those with no scope, are recalled.

A first message is stored as a reply to an event of the kind `first-message`, so the model reads it as her own.

Group chats are in [group-chats.md](group-chats.md), with what a persona knows from her other chats.

## Taking back

`PrivateChatService.undo` and `rollBackTo` use the core's `SummarizerService.takeBack(joi, first)`: it deletes the message and all after it (softly), the summaries that reach into their time, and the
memories made in them. It throws an `IllegalStateException` while she answers. Every open view of the chat hears of it through `ChatService.Feed.takenBack`. `ChatService.stop` ends a reply and stores what was shown.

## Pages

`SpicyTabs` contributes them to the core's workspace, the dialog of a persona, and User Settings. `SpicyFeatures.hiddenTabs` hides the core's pages they replace.

- `PersonasPart`: a `TabDock` with `BrowseView` and a `ChatView` or `GroupChatView` per open chat. Its state has the layout, the open chats and the group.
- `TalkView`: what `ChatView` and `GroupChatView` have alike: the bubbles, the row to write in with its uploads, the panel in a `SplitLayout` whose position the browser keeps. In a narrow tab the panel lies over the chat.
- `ChatView`: follows the conversation through `ChatService.Feed` from its attach to its detach, and draws the pieces of a reply every 100 ms.
- `TextsPanel`: a settings tab with built-in and own texts, for the wizard's templates and the chat media.
- `SpicyJavascriptLibrary.pastePictures`: pasted pictures go to the `PictureField` or `PhotosField` of the dialog that has the focus, else the one under the pointer, else the first.
- `Picture`, `PictureField`, `PhotosField`: pictures are resources of the user (`PictureService`). An upload has no owner until the entity is saved and is swept after an hour without one.

A class that uses an injected service in its constructor needs `@Configurable(preConstruction = true)`.

## The wizards

`Wizard` has no UI in it: `PersonaWizard` and `GroupWizard` bring their fields, their system prompt and how a draft is filled and finished; `WizardBase` is the chat. `WizardDialog` is the page of both.

- A turn: `say`, `ask`, `write` or `rewrite` puts the message of the user into the draft and gives a `Request` of copies; `run` asks the model on another thread and tells each round to a listener; `take` puts the
  round into the draft on the page; `end` takes the message of the user back when nothing was answered.
- The functions `ask_user`, `write_fields` and, for a group, `write_property` are only described to the model. `WizardBase` reads the calls itself, also those written as text (`WrittenCalls`), and answers what was
  written, locked or wrong (an age under 18). A turn ends when the model calls nothing, asks the user, or after eight rounds.
- **Prompt cache:** the system prompt and the functions are the same for every request of a draft. What the user changed or locked by hand goes into the new message (`SpicyPromptField.WIZARD_TURN`), which is
  stored as it was sent (`WizardMessage.sent`). `PersonaDraft.known` is what the model knows of the fields. The session is the kind of the wizard with the uuid of the draft.
- When the chat no longer fits, `PersonaDraft.since` moves on to where about half of the room is free, and the whole draft is told again.
- `PersonaDraft` holds the drafts of both (`kind`). Everything in it is an extended attribute. A property of a group the user or the model made up has the key `own:<name>`.
- `{{char}}` and `{{user}}` stay as they are in the prompts of the wizards (`WizardTemplateData`), since the model writes them into the fields.

`WizardField` is the list of the fields of a persona: a new one needs an entry there and a line in `fill` and `finish`. The fields of a group are those of `GroupField`; a new one needs a description in
`GroupWizardImpl`.
