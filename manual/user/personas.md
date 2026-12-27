# Groups, personas and profiles

*Personas* is the first tab of the application. It shows one level of your groups at a time; the path above it leads back up, and the search looks through all groups and personas.

## Groups

A group is a world, or a place in one. Click it to open it. The buttons on it edit, move and delete it.

What you write in a group is known to every persona in it and in the groups inside it: where it is, the world, the period, the tone, the rules, how people stand to each other, and properties of your own.

- **A property left empty is taken from the group above.** The dialog shows what that is, and which group it comes from.
- **Lore adds up:** a persona knows the lore of her group and of all groups above it.
- **Medium** is what the chats in the group are in the story ([Chat media](#chat-media)).
- **Actions** are there for all personas and group chats in the group ([Actions](#actions)).
- **Moving** asks where to, and whether the days of the story are counted as in the new place.
- **Deleting** a group that is not empty asks whether its content moves one level up or is deleted with it.
- **The wizard** writes a group with you: [The wizards](#the-wizards).

## Personas

A card shows her picture, name, age and the start of what you wrote about her. A number on it counts replies you have not seen. Click it to chat. A right click offers a chat with another profile,
reworking her with the wizard, and changing the order.

*New persona* asks for a name and opens her dialog. The *Persona* tab has:

| Field | What it is for |
|---|---|
| Picture | uploaded, pasted with Ctrl+V, or taken from her 3D model |
| Age | 18 or more; may be empty |
| Talkativeness | how often she speaks up in a [group chat](group-chats.md) |
| Medium | what your private chat with her is in the story ([Chat media](#chat-media)) |
| About | her character and way of speaking; the start of it is on her card |
| Backstory | her past |
| Appearance | how she looks; her 3D model is used instead when she has one |
| Example lines | a few lines as she would say them |
| First message | what a new chat begins with; empty when you begin |
| Actions | what you can do in her chats instead of writing ([Actions](#actions)) |

Write `{{char}}` for her and `{{user}}` for yourself, and the names are put in. *Model and voice* has her name, model, voice and personality; the other tabs her 3D body, animations and prompts. Changes are saved as you make them.

## The wizards

*Persona wizard* and *Group wizard* make a persona or a group with you, in a chat with the model. The draft stands beside the chat and fills while you talk.

1. Choose the group it goes into, and for a persona the kind. Then write what you want, as much or as little as you know.
2. The model asks what is open, with answers to pick from. Pick one, write your own, or choose *You decide*, and press *Send the answers*. You can also just write on.
3. It writes the fields on the right, and changes them when you ask for something else. *Ask me questions* and *Write the draft* do what they say with one click.
4. In the draft you can edit everything, have a field written again (with a wish, such as "more sarcastic"), or lock a field so that the model leaves it alone. It is told what you changed, and the chat says when it wanted to change a locked one.
5. *Create persona* or *Create group* makes it. Until then nothing is made; a draft you leave is kept with its chat under *Continue a draft*.

*Stop* ends an answer; what was written until then stays.

*Rework with the wizard*, in the menu of a card (right click), opens the wizard with what you have already. It changes when you save.

For a persona the model knows the world of the group, the personas in it, and the [medium](#chat-media) of the chat, so a first message fits a phone or a talk in person. For a group it knows the groups around
it, whose properties it does not repeat, those beside it, and the personas in it. It can add properties of its own, such as *Currency*. The picture and the medium of a group are in its dialog.

The kinds of persona are in *User Settings → Wizard templates*. Duplicate a built-in one to change it.

## Profiles

A profile is who you are in a chat: a handle, a name, a picture, an age, pronouns, and what the personas know about you. They are in *User Settings → Profiles*, and one of them is used for new chats.

- **Handle** is what you see in the app, on the page and on the phone: in the list of profiles, and where you choose whom to chat as. Personas are not told it when you give a name.
- **Name** is what the personas call you, and what `{{user}}` stands for. Leave it empty to be called by the handle.

A persona has a separate chat with each profile, and remembers each separately. To her, two profiles are two people. A memory can be marked as recalled in every conversation.

### Profile photos

A profile can have up to 30 photos. Add them in the profile, or click the section and paste them with Ctrl+V, and write what is on each.

Personas you chat with as this profile can look at them on their own: they read your descriptions and open the photos they want to see. This needs a model marked as *Multimodal* in *Models*; with another one they don't know that
there are photos.

## Actions

An [action](chat.md#actions) is something you can do in a chat instead of writing. *Add an action* in the dialog of a persona or a group:

| Field | What it is for | Example |
|---|---|---|
| Name | what the menu in the chat says | Tip |
| Asks for a value | whether you enter something when you do it | ticked |
| What the chat shows | what you see of it; the name when it is empty | `You sent {{arg}} credits` |
| What the model is told | what the persona gets, word for word | `System message: User {{user}} sent you {{arg}} credits` |

`{{arg}}` is what you entered (`{{args}}` is the same), `{{user}}` your name and `{{char}}` hers. The (i) in the fields lists the others. A field with a mistake turns red and says what is wrong.

A persona has her own actions and those of the groups she is in. When two have the same name, the nearer one counts.

## Chat media

The medium is what a chat is in the story: messages on the phone, a talk in person, a terminal, letters, a radio, astral projection. The personas are told, so they know whether you are in the same room.

The nearest choice counts:

1. the persona's own, for your private chats with her, or the group chat's own;
2. the one of the group it is in, then of the groups around that;
3. the *Default medium* in *User Settings → Chat media*, which is the phone at first.

The field shows what counts while you choose nothing, and where it comes from. In *User Settings → Chat media* you read the texts and write your own. Duplicate a built-in one to change it.

**What can be done in it** is ticked under each text of yours:

- *Emoji reactions*: the personas tag messages with an emoji, and you theirs ([Reactions](chat.md#reactions)). Of the built-in media only the phone has them.
- *Photos*: a persona with a 3D body sends pictures of herself ([Photos](chat.md#photos)). Of the built-in media only the phone has them.
