# Groups, personas and profiles

*Personas* is the first tab of the application. It shows one level of your groups at a time; the path above it leads back up, and the search looks through all groups and personas.

## Groups

A group is a world, or a place in one. Click it to open it. The buttons on it edit, move and delete it.

What you write in a group is known to every persona in it and in the groups inside it: where it is, the world, the period, the tone, the rules, how people stand to each other, and properties of your own.

- **A property left empty is taken from the group above.** The dialog shows what that is, and which group it comes from.
- **Lore adds up:** a persona knows the lore of her group and of all groups above it.
- **Medium** is what the chats in the group are in the story ([Chat media](#chat-media)).
- **Moving** asks where to, and whether the days of the story are counted as in the new place.
- **Deleting** a group that is not empty asks whether its content moves one level up or is deleted with it.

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

Write `{{char}}` for her and `{{user}}` for yourself, and the names are put in. *Model and voice* has her name, model, voice and personality; the other tabs her 3D body, animations and prompts. Changes are saved as you make them.

## The persona wizard

The wizard writes a persona with you.

1. Choose the kind of persona and the group, and write what you know already. Everything else may stay empty.
2. *Ask me questions* brings a few questions with suggested answers. Pick one, write your own, or leave it to the model. Ask for more as often as you like, or skip this.
3. *Write the draft* fills the fields on the right. Edit them, have one written again (with a wish, such as "more sarcastic"), or lock one so that a new draft leaves it as it is.
4. *Create persona* makes her. Until then nothing is made; a draft you leave is kept under *Continue a draft*.

*Rework with the wizard* opens the wizard with the fields of a persona you have; she changes when you save.

The model knows the world of the group, the personas in it, and the [medium](#chat-media) of the chat, so a first message fits a phone or a talk in person.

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

## Chat media

The medium is what a chat is in the story: messages on the phone, a talk in person, a terminal, letters, a radio, astral projection. The personas are told, so they know whether you are in the same room.

The nearest choice counts:

1. the persona's own, for your private chats with her, or the group chat's own;
2. the one of the group it is in, then of the groups around that;
3. the *Default medium* in *User Settings → Chat media*, which is the phone at first.

The field shows what counts while you choose nothing, and where it comes from. In *User Settings → Chat media* you read the texts and write your own. Duplicate a built-in one to change it.
