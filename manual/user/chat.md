# Chatting

A click on a persona opens her chat in a tab beside the overview. Drag tabs to put chats side by side. The open chats are there again when you come back.

In a window as narrow as a phone, the overview or one chat has the whole page: the arrow in front of her name goes back. The button at the top, with the name of the page, opens the menu.

- **Enter** sends, **Shift+Enter** begins a new line. Files can be chosen with the paperclip, pasted or dropped, with or without words ([Files](#files)).
- **Typing…** shows that she thinks or writes. Open it to read what she thinks.
- **Write again while she answers** and she stops: what she was writing is dropped, and she answers all your messages together.
- **Stop** ends her reply. What she had written so far stays.
- **Write it anew** (the round arrows under the last reply) takes her last reply back, and she answers the same again, with your images and files. It works for what she wrote on her own too, not for her first message.
  The old reply is gone. If she fails or you stop her before she says anything, your words are in the field again, as after *Undo*.
- **Undo the last exchange** (above the chat) takes back what you said last and her answer. Your words are in the field again, before what you have written there since.
- **Roll back to here** (under a message) takes back everything after that message, after asking.

What is taken back is forgotten: the memories and summaries made of it go too, and the files you sent and she made in it. A file she only changed stays as it is. If you say it again, attach the files again.

The person button above the chat opens a panel with what you wrote about her, how her [categories](personas.md#categories) stand, what she remembers with this profile, the summaries of this chat and its files. Drag the line between the chat and the panel to make it wider; the browser remembers where you left it. With more than one profile, the list above the chat opens
the chat with another one.

With a 3D body she can be seen and heard in a [video chat](video-chat.md). She can also [write first](wake-ups.md). Several personas at once are a [group chat](group-chats.md). She knows here what was said there, and the other way round.

## Summaries

What is long past stands in her prompt as a summary, not word for word. *User Settings → General* says when summaries are made, for all personas; a persona can have her own values in her settings:

- **Summarize after a pause:** minutes without a message, 45 at first. **0 turns it off.** Then a day is summarized once, when it is over.
- **New day starts at:** 04:00 at first. The summary of a day is made then, and the next day of the story begins.
- **Always summarize after:** the share of the model's context past which the oldest messages are summarized. It works with the pause off too, so a chat never outgrows the model.

With the pause off, more of the day stands in the prompt word for word: she remembers it exactly, and the model is not used in between.

## Actions

An action is something you do instead of writing, such as sending a tip. The button with the lightning beside the message field has the ones of this chat. Some ask for something first, such as how much and a message. What you did stands in the middle of the chat in a colour of its own, and she answers it like a message.

You set them up yourself, on a persona or on a group: [Actions](personas.md#actions).

## Requests

With a request a persona asks you to do something, such as sending her money. It stands under her words, or alone when she wrote none, and has what you need to answer:

- **Yes or no:** two buttons.
- **An action:** a button that does it. When it asks for values, the ones she named are filled in already, and you can change them.
- **Something to write:** the message field says what it is, and your next message is the answer. Until then the [actions](#actions) are off.

A request with buttons can be ignored: write a message or do something else. She is told that you refused the action, or that you did not answer. A request is open until you say or do something. *Undo* opens it again.

You decide what a persona can ask for: [Requests](personas.md#requests).

## Reactions

In a chat on the phone, messages can be tagged with an emoji. Another [medium](personas.md#chat-media) has it when it is ticked there.

- **You:** the smiley under a message of a persona offers some emojis, and a field for any other one. A message has one emoji of yours: another one takes its place, and a click on it takes it away.
- **She:** she tags your message beside her words, or instead of them. Then the chat says "Mira reacts with 😂" and there is no message.

When you write nothing for a minute after your emoji, she answers it with a message. When you write, she is told of the emoji with your message instead. Another emoji begins the minute anew, and one you take away in time is not answered. In a [group chat](group-chats.md) the personas tag each other's messages too, and everyone there is told.

## Photos

In a chat on the phone, a persona with a 3D body can send photos of herself: ask for one, or she sends one because she wants to. She is on it in what she wears now, and chooses the pose, her expression, and how much of her is seen.
Another [medium](personas.md#chat-media) has it when it is ticked there. A click on a photo opens it alone.

Her poses are the animations of her body, so give her some, with names that say what they show. A photo takes some seconds. It is also among her files, in the folder `/photos`, and goes when the message is taken back.

Without a 3D body, or on a server without the browser that draws photos ([Installing](server.md)), she can't send any.

## Voice messages

In a chat on the phone or the radio, a persona with a voice can answer with a voice message: ask for one, or she sends one when she wants to. What she writes is not spoken. It shows as a play button and a waveform that fills while it plays: click or drag in it to go to a place. Open *Show as text* to read what she says.
Another [medium](personas.md#chat-media) has it when it is ticked there.

She has a voice when a *TTS model* and a *Voice actor* are chosen for her, under *Model and voice* or in your User Settings. A message is at most a minute and a half long, and she needs the time the speech server takes to speak it.
When the speech server does not answer, she writes instead.

The audio is among her files, in the folder `/voice`, and goes when the message is taken back. In a [video chat](video-chat.md) she sends none, as you hear her there anyway.

## Files

- **Images** go with your words when her model can look at images. When it can't, they are refused with a message.
- **Any other file** goes into her folder `/inbox`, and she is told of it. She can read texts (also Markdown, CSV and code) and the text of PDFs. She can keep and pass on other files, but not read them.
- **What she writes** as a file, such as a letter you asked for, is under her message. A click downloads it. A struck out name is a file that is no longer there.
- When a message can't be sent, or you stop her before she says anything, your words and files are back in the field.

*Files* in the panel beside the chat shows everything she has in this chat: look at a file, download it, add or delete some. She sees what you put there. A persona has files of her own with each of your
profiles, and knows nothing of the others.

How large a file may be, and how many she keeps, is set under *Administration → App settings*. Up to 10 files and 4 images go with a message.
