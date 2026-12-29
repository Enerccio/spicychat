# Video chat

`ChatView` puts a `VideoStage` behind the transcript of a private chat. The core has the viewer (`ModelViewer`) and the lip sync; what she does is decided on the server and reaches the page through push.

- **`VideoChats`** is the `CharacterStage` of the application and knows the open screens. A gesture or an expression goes to the conversation she has a turn in (`BEFORE_PREPARE` to `AFTER_CLEANUP`), a change of her body, mood or
  stance to all screens that show her.
- **`VideoChats.chat`** starts the turns of private chats, the user's and those of `Wakes`. While the video of the conversation is open the turn is spoken in pieces (`TurnInput.speak`, `pieces`), and each piece goes to the
  screens of that conversation. `hush` cuts off what was asked for before it.
- **What she can do:** `SpicyConversations.seen` says whether the video of the conversation is open, at the start of each turn. While it is not, the core leaves out the functions that only move her (`TurnToolProvider.needsSight`:
  `play_animation`, `set_stance`, `end_stance`, `set_expression`), her expressions and her stance; the functions for her clothes stay. The master prompt reads `{{videoChat}}`. The functions come first in a prompt, so opening or
  closing the video costs one reading of the whole prompt.
- **`BodyDirector`** decides what plays, without anything of the page: idle or talking (`AnimationRoles` of the persona, another than the last one when there are several), a gesture once in between, a stance in place of all.
- **`VideoStage`** shows the body with its parts and colours, plays the animations the director names, and gives the face of her mood to the viewer (`setFace`). Without a voice she talks from the first word to the last; with one,
  from the first sound to the last. It opens on attach and closes on detach, so a chat in a hidden tab shows and speaks nothing.
- **`VoicePlayer`** and `spicy-voice.js` play the pieces in their order. Each is fetched at an address of its own for the session and dropped after it was played. The mouth follows the clock of the sound (`joi-lipsync.js`).

The words of a reply are stored before it is spoken. Stopping a turn that only speaks keeps the message.

`BodyDirectorTest` has the rules of the director. `VideoChatsTest` runs turns with a speech server of the test and a body of the core's `TestCharacter`.
