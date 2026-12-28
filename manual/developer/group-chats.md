# Group chats

## Entities

| Entity | What it is |
|---|---|
| `GroupChat` | name, profile, group, and as attributes the picture, who chooses the speaker (`SpeakerChoice`), the limit of lines and the model |
| `GroupMember` | a persona in it, with her core `Conversation` of the kind `group`. One row however often she comes and goes; `present` is what her last `JOINED` or `LEFT` line says |
| `GroupLine` | one line of the transcript, ordered by id. `message` is the turn in the core that said it, `heard` the last line she had been told then |

`GroupChatService` is the transcript: who is in, what was said, what a member has not heard (`unheard`), taking back. It starts no turns.

## A round

`GroupTalk` runs one round for each chat on a virtual thread, in a request scope of the user, whether a page shows the chat or not. `GroupDirector.next` names who speaks; the turn is an ordinary
`ChatService.chat` whose input is the unheard lines, rendered by the templates `GROUP_TURN` and `GROUP_NOTE`. After the core stored the reply it becomes a `GroupLine`, then what she did with the functions is done.
Pages follow it with `GroupTalk.watch`.

- When the user says something, the turn that runs is taken back with `ChatService.withdraw` and the round begins anew: nothing of it was stored, so the next one hears all the lines.
- What the user did (`GroupLine.shown`, [Actions](personas.md#actions)) is told as its text has it, without a name before it.
- A [request](personas.md#requests) ends the round. The others read it as `[asks …]` after her words, and how it was answered from `GroupLine.note`. Whoever asked has the word first then.
- `SpeakerRules` and `Names` are the rules, without Spring. `GroupDirector.setRandom` makes the draw predictable in a test.
- `GroupTools` has the functions. They only check the call: leaving and inviting happen after the line is stored, so that they stand after it and go with it. Their descriptions name nobody, for the prompt cache.
- A `BEFORE_STORE` listener in `GroupTalkImpl` cuts a reply where the model begins to write for another one, and drops a time the model copied.
- Reactions stand on both lines: on the one she did it in (`GroupLine.reaction`, `reactedTo`) and on the one that was tagged (`reactions`), and go when the first is removed. The function names whose message is meant.
  `GroupPrompts` tells the others after the line it was done in; a line with only an emoji is one of kind `SILENT`.
- Sent files and images are kept with the line and copied for each member when she is told of them.

Taking back removes the end of the transcript. For each member the core's `takeBack` starts at her first message in it.

## What the core is told

`SpicyConversations` answers for the conversation of a member: the chat's profile and its memory scope, no body, the model of the chat (`ConversationContext.chatModel`), and that the input names its speakers
(`namesSpeakers`), so a summary does not put the user's name before it. `GroupPrompts` gives the world and who else is there.

`WrittenCalls` of the core finds calls a model wrote into its words, takes them out and makes them.

## What she knows from elsewhere

`Elsewhere` writes the block of her other chats with the same profile (`OTHER_CHAT`), for private chats too. It stands before the summaries, so it is kept with the chat (`KnowsElsewhere`) and made again only when the chat was
summarized, or rested for ten minutes and there is news. `forget` clears it in all her chats when something is taken back or a chat is deleted.
