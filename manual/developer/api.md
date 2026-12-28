# The HTTP API of the application

The phone app uses the core's calls (pairing, bodies, voice) and ours, all under `/api/v1/`. Ours are in `joi-protocol/openapi-spicychat.yaml` and `joi-protocol/schemas`: these files are the source of truth,
the records in `ApiRecords` follow them, and `SpicyProtocol.swift` is written from them. Change them together:

1. the schema and the document;
2. the record and `ChatsApi`;
3. `python3 tools/swift_protocol.py` writes the Swift types (`--check` only compares).

`ChatsApiTest` compares the records with the schemas and the calls with the document, and runs the calls against a fake model.

## How it is built

- **`ChatsApi`** is a `JoiApiRoute`: a list of `Endpoint`s the core's `JoiApi` serves after it has checked the credentials. A call whose body may be large is marked with its limit. A chat, private or group, is found by its
  uuid through `findForUser`.
- **`Entries`** makes the lines of a chat, without the reasoning. **`Uploads`** keeps a sent file on the disk until a message takes it; when the message is not stored, it goes back.
- **`LiveStream`** runs the event streams. Each ends when its credentials do, and the app connects anew.

| Stream | What it tells |
|---|---|
| `events` | that something is new in any chat of the user |
| `chats/*/events` | typing, the words as they come, changed lines, whether somebody is busy |
| `chats/*/video` | her body, face, animations and the pieces of speech. An open stream counts as an open video chat, so replies are spoken |

When the video stream opens and the package of her body (`.joia`) is missing or older than her animations, it is made first, and the event `body` names it. Otherwise the phone would show her without the new animations.

**Reactions:** `reactions` of a chat says whether its medium has them. Each entry lists those on it, `mine` being the user's. `POST chats/*/react` sets the user's emoji on a persona's message, or takes it away without one; the event
`reactions` brings the new list of an entry. A turn of hers with only an emoji is an entry of the kind `note`.

**Actions:** `actions` of a chat lists what can be done in it, `POST chats/*/act` does one, with `arguments`, one value for each name in the action's `arguments`. `argument` does the same for an action that asks for one thing. The entry has the kind `action` and in `text` what the chat shows; what the model is told is not sent.

**Requests:** `request` of an entry of the kind `persona` is what she asks for; `text` of the entry may be empty. It is open until an entry of the kind `user` or `action` comes after it, or a turn runs that has such. `answer` in it says how it is answered: `yes_no` with
`POST chats/*/answer`, `text` with the next `say` (`act` is refused before it), `action` with `act`. Anything else that is said or done refuses it.

**A changed picture** of somebody in the chat sends `reload`: the app loads the chat anew.

**More than one message in a turn:** when the user writes before the reply is there, the turn ends with `entries` without any, and a new one begins. Its `typing` has the first message in `said` and the others in `more`. In the
transcript they are entries with one `exchange`.

## Pushes

- **`PushDevices`** holds a `PushDevice` for each paired phone: Apple's token, the phone's key, and what it wants to be told of. The row belongs to the credential of the pairing. The same app paired anew replaces its old row.
- **`Pusher`** hears of every message through `NewMessages`, waits 4 seconds, and sends nothing when the chat was seen by then.
- **`PushCipher`** encrypts who wrote and the first 300 characters with the phone's key (AES-256-GCM). Apple sees that something is new, the id of the chat and the number for the badge.
- **`Apns`** speaks HTTP/2 with Apple and signs with the key of the team, which is stored encrypted in the settings (`PushSettings`, `PushFields`). A token Apple calls gone is dropped.

`spicychat.apns.server` (`SPICYCHAT_APNS_SERVER`) names another server in place of Apple's, to look at pushes without a key of Apple's: any P-256 key does then.
