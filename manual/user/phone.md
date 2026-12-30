# SpicyChat on an iPhone

The app shows the same groups, personas and chats as the page. Personas, groups and profiles are made and edited on the page.

## Connect

The app needs the address of your server, as the phone reaches it.

- **With the camera:** on the page open User Settings → Access → *Pair a device*, scan the code with the phone's camera, open it in SpicyChat and press *Approve* on the page.
- **With a code:** enter the address in the app and press *Connect*. On the page open User Settings → Access → *Connect a device* and enter the code the app shows.

The app warns when the connection is not encrypted. Pair over plain `http` only in a network you trust.

*End the pairing* in the settings of the app disconnects it. A lost phone is taken out with *Revoke* in User Settings → Access. The chats stay on the server.

## Chat

- Tap a group to open it, a persona or a group chat to talk. When you have several profiles, hold a persona to choose the one to chat as.
- A line on the picture of a persona says what she does right now, if she lives by a [schedule](personas.md#schedule).
- **+** sends a photo or a file. *Take Photo* opens the camera, *Photo* takes some of your library. *Paste* in it takes the photos and files you copied in another app. Photos need a model that sees images.
- The lightning has the [actions](chat.md#actions) of the chat. It is only there when there are some.
- A [request](chat.md#requests) of a persona has its buttons under her words. When you have to write the answer, the message field says what.
- A [voice message](chat.md#voice-messages) plays in the chat, also when the phone is on silent. Tap in the waveform to go to that place; *Show as text* has the words. It stops when you leave the chat.
- While she writes, the send button is *Stop*. It keeps what is there. Write something and it sends: she drops her reply and answers all of it.
- The menu above the chat has *Undo*, and *Writing on their own* with the waits and quiet hours ([wake-ups](wake-ups.md)). In a group chat it also has *Let them talk* and *Who is here*.
- Hold a message to copy it, to *React* to a persona's with one of eight [emojis](chat.md#reactions), to have the last reply *written anew*, or to *Roll back to here*: everything after it is taken back.
- To speak instead of typing, use the microphone of the keyboard.

The camera above a private chat opens the [video chat](video-chat.md), when she has a 3D body.

## Sounds

The app plays a sound when you send a message, and when one comes in the open chat. It is silent when the phone is, and in a video chat. Turn it off with *Sounds* in the settings of the app.

## Notifications

The app tells you when a persona writes while nobody has the chat open. A tap opens the chat. In the settings of the app choose *When a persona writes on their own*, *Replies*, or both.

Who wrote and the words are encrypted for your phone: Apple passes them on without being able to read them.

The administrator of the server sets this up once, in Administration → App settings → *Push notifications to phones*:

1. In the Apple developer account make a key for the *Apple Push Notifications service* and download its `.p8` file. Apple gives it only once.
2. Enter the team ID, the key ID and the text of the file. The bundle ID can stay empty, unless you signed the app under another one.

The app has to be signed by the same team.
