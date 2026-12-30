# Groups, personas and profiles

*Personas* is the first tab of the application. It shows one level of your groups at a time; the path above it leads back up, and the search looks through all groups and personas.

## Groups

A group is a world, or a place in one. Click it to open it. The buttons on it edit, move and delete it.

What you write in a group is known to every persona in it and in the groups inside it: where it is, the world, the period, the tone, the rules, how people stand to each other, and properties of your own.

- **A property left empty is taken from the group above.** The dialog shows what that is, and which group it comes from.
- **Lore adds up:** a persona knows the lore of her group and of all groups above it.
- **Medium** is what the chats in the group are in the story ([Chat media](#chat-media)).
- **Categories the personas fill in** are what changes with a persona, such as where she is ([Categories](#categories)).
- **What personas may do** counts for all personas in the group who have no choice of their own ([What personas may do](#what-personas-may-do)).
- **Actions** are there for all personas and group chats in the group ([Actions](#actions)).
- **Requests** can be made by all personas in the group ([Requests](#requests)).
- **Templates**, the second tab, are the prompts of all personas in the group ([Templates](#templates)).
- **Moving** asks where to, and whether the days of the story are counted as in the new place.
- **Deleting** a group that is not empty asks whether its content moves one level up or is deleted with it.
- **The wizard** writes a group with you: [The wizards](#the-wizards).

## Personas

A card shows her picture, name, age and the start of what you wrote about her. A number on it counts replies you have not seen. If she lives by a [schedule](#schedule), a line on the picture says what she does right now and where. Click it to chat. A right click offers a chat with another profile,
reworking her with the wizard, and changing the order.

*New persona* asks for a name and opens her dialog. The *Persona* tab has:

| Field | What it is for |
|---|---|
| Picture | uploaded, pasted with Ctrl+V, or taken from her 3D model ([Picture from the 3D model](#picture-from-the-3d-model)) |
| Age | 18 or more; may be empty |
| Talkativeness | how often she speaks up in a [group chat](group-chats.md) |
| Medium | what your private chat with her is in the story ([Chat media](#chat-media)) |
| About | her character and way of speaking; the start of it is on her card |
| Backstory | her past |
| Appearance | how she looks; the description of her 3D model is used instead when it has one |
| Example lines | a few lines as she would say them |
| First message | what a new chat begins with; empty when you begin |
| Lore she made up | what she made up about herself in her chats ([Lore she makes up](#lore-she-makes-up)) |
| What personas may do | what she can do by herself ([What personas may do](#what-personas-may-do)) |
| Actions | what you can do in her chats instead of writing ([Actions](#actions)) |
| Requests | what she can ask you to do ([Requests](#requests)) |

Write `{{char}}` for her and `{{user}}` for yourself, and the names are put in. *Model and voice* has her name, model, voice and personality; the other tabs her 3D body, animations and prompts. Changes are saved as you make them.

### Picture from the 3D model

*From the 3D model* opens a window with her active body. What is in the bright frame will be on the picture.

- *Outfit* dresses her for the picture. What she wears in her chats stays as it is.
- *Animation* moves her, *Pause* holds her in the moment you like.
- Drag to turn her, or choose *Moves* and drag to move her in the frame. The wheel or two fingers zoom.

*Take the picture* makes it her picture. A new picture shows in the open chats at once.

## Templates

The templates are the texts a persona is told: the master template with who she is, how summaries are written, what she is told when she writes on her own, and so on. You can change each of them in three places, and the nearest one counts:

1. the persona's own, in the *Templates* tab of her window;
2. the one of her group, then of the groups around that, in the *Templates* tab of the group;
3. yours, in *User Settings → Prompts*. Without one there it is the built-in text.

An empty template shows greyed out what is used instead; in a group it also says which group that comes from.

- The [wizards](#the-wizards) use the templates of the group you make the persona or group in.
- *Group chat: who speaks next* is taken from the group the chat is in.
- The prompts that describe a 3D model are only in your User Settings.

When you change a template or move a persona to a group with others, her model reads the whole prompt again, once.

## Lore she makes up

Ask a persona something nobody has written down, such as the name of her mother, and she makes it up and keeps it. From then on it is true in all her chats, also in groups.

What she made up is listed in her dialog under *Lore she made up*. Change what does not fit, or take it out. Your own texts about her are never changed.

*Undo*, *Roll back to here* and *Write it anew* also take back what she made up in the messages they take back. What you have changed yourself stays.

When you do not want it, set *Make up lore* to *No* under [What personas may do](#what-personas-may-do). What is in the list still holds until you take it out.

## Categories

A category is something that changes with a persona, such as *Location* or *What she wears*. You name it in a group, and say what it is about. All personas in the group and in the groups inside it have it.

You don't say how it stands: she decides it when it comes up, for example when you ask where she is, and keeps to it until it changes. Each chat has its own, and in a group chat each persona.

- **After a night it is open again.** That is when the day is over and nobody has written for a while. While you talk it stays, also past midnight.
- The panel beside the chat shows how it stands. Change it there and she hears of it with your next message. Empty it and it is open again. In a group chat it is under *What this persona knows*.
- *Undo*, *Roll back to here* and *Write it anew* bring back what was there before.

## Schedule

A persona can live by a week with fixed hours, such as work or training. In her settings, tab *Persona*, tick **Lives by a weekly schedule** and add the times: the days, from when until when, what she does and where. An end before the start is on the next day. The times are those of the server, or of her [time zone](#time-zone) if she has one; the clock stands above the list.

- **When you start to chat,** she is where the schedule has her, and knows what is still planned for the day. Where she is stands in the category *Location* in the panel beside the chat. If a group has a category *Place*, *Where* or *Whereabouts*, that one is used.
- **Half an hour before** something begins she hears of it with your next message, so she can get ready or say that she has to go. She also hears when it begins and when it is over.
- **While you chat** she goes from place to place herself. She may be late or skip something.
- What you or she wrote into *Location* since the current entry began stays.
- **When nothing is planned,** or without a schedule, she decides herself where she is.

Unticking it keeps the list for later. The [wizard](#the-wizards) can write the schedule too.

### Moods

She is in one mood at a time. It is rolled with your first message of a day, and with the first one after two hours in which nobody talked with her, in any chat. How likely each mood is stands in *User Settings*, under *Moods*.

A time of the schedule can have **other moods**. Tick *Other moods at this time* and untick what does not fit, such as *Sleepy* in the training hall. The number beside a mood says how likely it is compared with the others, and the share stands next to it. The choice counts when the mood is rolled at that time.

While you chat, her mood stays, also when something of the schedule begins; she can still change it herself. A mood you choose in her settings stays until the next roll after you have chatted.

### Time zone

A persona counts the days of her story and knows no dates. Give her a **time zone**, below the schedule, and she is told the real day, date and time there with every message. She also knows her whole week.

The times of her schedule are then those of the zone. When you choose one, the times that are there move with it, so that everything stays at the same moment: 09:00 in Prague becomes 17:00 in Tokyo. Below each time stands when that is on the server. Clocks that go forward or back count too: work at 09:00 in Tokyo stays at 09:00 there, and the time on the server changes.

## Names and places

Models like the same few names. With the extensions for names and places the [wizards](#the-wizards) take names from lists instead: real ones of many countries, new ones in the style of a people or a legend, real places.

The administrator installs them ([Settings of the server](server.md)). *User Settings → What personas may do → Names and places* says which lists count; at first all do.

A persona uses them only with *Look up names* under [What personas may do](#what-personas-may-do). It suits one who makes up a lot about herself. A reply with a new name takes a little longer.

## The wizards

*Persona wizard* and *Group wizard* make a persona or a group with you, in a chat with the model. The draft stands beside the chat and fills while you talk.

1. Choose the group it goes into, and for a persona the kind and her 3D body. Then write what you want, as much or as little as you know.
2. The model asks what is open, with answers to pick from. Pick one, write your own, or choose *You decide*, and press *Send the answers*. You can also just write on.
3. It writes the fields on the right, and changes them when you ask for something else. *Ask me questions* and *Write the draft* do what they say with one click.
4. In the draft you can edit everything, have a field written again (with a wish, such as "more sarcastic"), or lock a field so that the model leaves it alone. It is told what you changed, and the chat says when it wanted to change a locked one.
5. *Create persona* or *Create group* makes it. Until then nothing is made; a draft you leave is kept with its chat under *Continue a draft*.

*Stop* ends an answer; what was written until then stays.

*Rework with the wizard*, in the menu of a card (right click), opens the wizard with what you have already. It changes when you save.

*3D body* lists your 3D models with their pictures. The model reads how the one you choose looks and writes her to fit it, and the new persona has it as her body. The description and the picture of a 3D model are made under *Bodies*; without a description the model does not know how it looks, and the field says so. A persona you rework keeps her body, and the model knows how it looks.

A persona's [schedule](#schedule) is written when you ask for one, a line for each time: `Mon-Fri 09:00-17:00 | Work at the front desk | the city archive`. You can edit the lines like any other field.

For a persona the model knows the world of the group and the personas in it. It sees who they are and how they look, and can read each of them in full, with what she settled about herself in chats. So a new one is no copy of them, and can be tied to them: a sister, a rival, the same accident told from the other side. It changes nothing about the others. It also knows the [medium](#chat-media) of the chat, so a first message fits a phone or a talk in person. For a group it knows the groups around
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

## What personas may do

Beside talking and remembering, a persona can do some things by herself. Each is allowed or not:

| | What she can do | At first |
|---|---|---|
| Read and write files | give you texts as files, read what you send. Without it she cannot open your [files](chat.md#files) | yes |
| Organize files | move, join, edit, search and delete her files. Needs the one above | no |
| Make up lore | write down what she makes up about herself ([Lore she makes up](#lore-she-makes-up)) | yes |
| Look up names | take the names she makes up from lists ([Names and places](#names-and-places)) | no |
| Change the mood | change today's mood when a conversation moves her | yes |
| Change clothes | change the outfit and the parts of her 3D body | yes |
| Switch bodies | move into another of her 3D bodies | no |

The nearest choice counts: hers, then that of the group she is in, then of the groups around that, then the one in *User Settings → What personas may do*. The field shows what counts while you choose nothing, and
where it comes from. What her body has nothing for, such as outfits, she is not offered at all. Only allow what fits: with less to choose from, a persona is less often distracted.

After a change the next reply takes longer, as the model reads the whole chat again.

## Actions

An [action](chat.md#actions) is something you can do in a chat instead of writing. *Add an action* in the dialog of a persona or a group:

| Field | What it is for | Example |
|---|---|---|
| Name | what the menu in the chat says | Tip |
| Ask for a value | a table of what you enter when you do it, up to ten. One alone needs no name | Amount, Message |
| What the chat shows | what you see of it; the name when it is empty | `You sent {{arg}} credits` |
| What the model is told | what the persona gets, word for word | `System message: User {{user}} sent you {{arg}} credits` |

The table says what each value is called in the two texts. One alone is `{{arg}}` (`{{args}}` is the same). Several are `{{arg1}}`, `{{arg2}}` and so on, in the order of the table, and `{{arg}}` is not there then:
`{{user}} sent you {{arg1}} credits and wrote: {{arg2}}`. When you add a second value to an action, change `{{arg}}` in its texts to `{{arg1}}`.

`{{user}}` is your name and `{{char}}` hers. The (i) in the fields lists the others. A field with a mistake turns red and says what is wrong.

A persona has her own actions and those of the groups she is in. When two have the same name, the nearer one counts.

## Requests

A [request](chat.md#requests) is the reverse of an action: something a persona asks you to do. *Add a request* in the dialog of a persona or a group:

| Field | What it is for | Example |
|---|---|---|
| Name | what the persona knows it by; the chat shows it when there is no text | Ask for cash |
| When to use it | a hint for the persona; empty to leave it to her | When you are short of money |
| Let the persona write a value | a table of what the persona fills in, up to ten | Amount |
| What the chat shows | the request as you read it | `Send me {{arg}}$ in cash` |
| Your answer | yes or no, something you write, or an action you do | You do an action |
| What you are asked to write | for an answer you write: stands in the empty message field | Your real name |
| Action | for an action: which one, of the same dialog or of the groups above | Tip |

The values are named in the texts as in an [action](#actions): `{{arg}}` for one, `{{arg1}}`, `{{arg2}}` for several. When a value has the same name as one the action asks for, or both have only one, it stands in the field when you do the action.

A persona has her own requests and those of the groups she is in, in a group chat those of the group the chat is in. The nearer one of the same name counts. A request whose action is not there in the chat is not offered to her.
What she is told of your answer is the prompt *Answers to requests of personas*.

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
- *Voice messages*: a persona with a voice can answer with sound ([Voice messages](chat.md#voice-messages)). Of the built-in media the phone and the radio have them.
