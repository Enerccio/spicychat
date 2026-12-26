# Wake-ups and notifications

## When

- `WakesUp` is what `PrivateChat` and `GroupChat` have in common: `wakes` (the JSON of a `WakeSettings`, an extended attribute) and the column `wakesAt`, null when nobody writes.
- `WakeRules` holds the times without anything of the application: a random wait between the limits, moved out of the quiet hours in the user's zone, across changes of the clocks.
- `Wakes` has one timer (`spicychat.wakes.check-seconds`, a system property, 30 by default, 0 for never: the tests call `check()`). `WakeStore` finds the due chats of all users and stores times, in its own transactions.
- `begin` checks a due chat again and stores its next time **before** the turn, under a lock: no restart and no second look sends twice, and a turn that failed is not tried again at once. What is found due inside the
  quiet hours moves to their end.
- The time is rolled anew when the user's message is stored (`AFTER_STORE`, `GroupTalk.say`), when something is taken back, and when the settings are saved.
- `unanswered` counts the wake-ups since the user's last message, silent ones too, so that an empty chat comes to rest. In a private chat they are the messages with the event kind `wake`, in a group the lines with `woke`.
- `GroupChatServiceImpl.save` keeps `readAt`, `wakes` and `wakesAt` as stored: a dialog holds an old copy of the chat.

## The turn

- **Private:** a turn with the event kind `wake` and the text of `SpicyPromptField.WAKE`. A chat that is busy is passed over. `PrivateTools` offers `stay_silent` in every turn of a chat with wake-ups on, because
  functions must not change from turn to turn; it fails with a message when the user wrote.
- **Group:** `GroupTalk.wake` runs a round. Its first speaker is chosen by the director, who may take the one with the last word, and the same template goes into `GROUP_TURN` as `{{wake}}`. When she stays silent the round ends.
- A silent private wake-up is stored but not shown by `ChatView` and not counted as unread.

## Notifications

- `NewMessages` tells whoever watches a user what a persona wrote, in any chat. `PersonasPart` watches as long as the page is open, redraws the cards and calls `MessageNotices`.
- `MessageNotices` registers two sources with the platform's `NotificationService` and takes out the platform's own. The script shows a notification only when the page is hidden or without focus, one per chat. A click is the
  event `spicy-notice` of the page, which selects the tab Personas and opens the chat.
- `Pusher` hears of the same messages and tells the phones ([api.md](api.md)).
- A chat is seen when its view is attached; the cards are redrawn then.

`WakeRulesTest` and `WakesTest` move the clock with `AppClock.set`.
