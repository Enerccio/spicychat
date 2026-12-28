# CLAUDE.md

SpicyChat: a self-hosted web app and iOS app to chat with personas the user defines, in nested groups, alone or in group chats, with wake-ups and a 3D video chat. An application on
`joi-core`, as Joi (`../joi`) is. The rules shared by all LLM projects are in `../CLAUDE.md`.

**Status:** phases 0 to 8 of `PLAN.md` are there: login, models, nested groups, personas, wizards for both, profiles, private chats side by side with stop, undo and roll back, files in chats, group chats, personas who write on their own, notifications of the browser, video chat on the web, the iPhone app with pushes (not yet tried on a real phone), the Docker image and workflows. **`PLAN.md` is the design and the source of truth**: read it before working on anything. When the user shares a new idea or decision, write it into the
matching section (and into the phases and the decisions when it changes them); keep sections current instead of appending history.

## Where things are

- `../joi/CLAUDE.md`, `../joi/DESIGN.md`, `../joi/manual/developer/`: how the core and an application on it work. Start with `core.md` (what an application brings, the extension points), then
  `chat-turn.md`, `summaries.md`, `bodies.md`, `ios-app.md`, `testing.md`.
- `joi-core/CLAUDE.md`: read it before changing the core.
- `manual/developer/overview.md`: the modules, what the application gives the core, how to run and test it. `manual/developer/personas.md`: groups, personas, chats, the wizards and their pages.
- `manual/developer/group-chats.md`: rounds, who speaks, what a persona is told and knows from her other chats.
- `manual/developer/wake-ups.md`: when a persona writes on her own, unread messages and notifications.
- `manual/developer/video-chat.md`: her body, voice and lip sync in a private chat.
- `manual/developer/api.md`: our calls of the HTTP API, the event streams, pushes. `manual/developer/ios-app.md`: the iPhone app, JoiKit, how to build and test it.
- `manual/developer/packaging.md`: the image, the workflows, releases.
- `manual/user/`: how it is used; `server.md` is the installation.
- `../marginalia` is the template for structure and style.

## Rules of this application

- **One model.** No privacy mode, no private and public models or texts, no separate model roles in the UI (`PLAN.md` → One model). Do not bring them over from Joi.
- **Story time is relative.** What a model reads says "Day 12", never a real date or weekday. Real time is only for the UI, wake-ups, quiet hours and schedules, and for a persona the user gave a time zone (`PLAN.md` 4.21).
- **Ages are 18 or more,** for personas and user profiles, checked in the service.
- **Our entities point to the core's, never the other way.** What every application on the core could use, or a bug of the core, is changed in `joi-core`, with its tests and without changing Joi's behaviour.
- **What was said in one chat stays in its block.** A persona knows her own private chat and the groups she was in while she was there, nothing of the other personas' chats.

## Build

- Java 25, Maven 3.9. `mvn` on the PATH runs on JDK 24, which cannot compile for 25:
  `export JAVA_HOME=~/Library/Java/JavaVirtualMachines/corretto-26.0.2.1/Contents/Home`.
- Clone with `--recurse-submodules`. Run one Maven run, and one heavy thing, at a time.
- Build with `-am`, so that the platform and the core come from the submodules: `mvn test -pl spicychat-server -am -Dtest=SpicyChatContextTest -Dsurefire.failIfNoSpecifiedTests=false`. Without it Maven takes them
  from `~/.m2`, which Joi's builds use too: do not install a changed core there.
- Run: `SPICYCHAT_DATA=<folder> mvn -pl spicychat-server -am org.eclipse.jetty.ee11:jetty-ee11-maven-plugin:12.1.14:run -Djetty.http.port=8100`, then `http://127.0.0.1:8100` (Joi has 8090 and 8091).

## Coding style

- Vaadin Flow UI without a separate frontend. Spring **XML** wiring without Spring Boot: a new service or repository needs its bean. Hibernate, SQLite, Flyway with `hbm2ddl=validate`.
- `BaseEntity` / `OwnedEntity` / `ExtendableEntity`, soft deletes, `Jpa*Repository`, `*ServiceImpl`, `@CommonTx` / `@CommonTxReadOnly`. Ownership is checked through `findForUser`, never raw ids.
- **Prefer an `@ExtendedAttribute`** (no schema change) for a field no query, index or constraint needs. Add a column only when the database must see the value.
- **Migrations:** the application is deployed on the user's server (since 2026-12-26), so `V1__spicychat.sql` is frozen: never edit it, Flyway would refuse the server's database. A
  schema change is a new migration (`V2__...sql`). Joi's own database is frozen too: a changed entity of the core needs a migration there and one here. Never delete a user's database without asking.
- UI classes are made with `new` and `@Configurable` (AspectJ weaving). Updates from other threads go through `ui.access(...)`.
- UI texts in a localization enum and its bundle, CSS classes instead of inline styles, dialogs with focus and keyboard submit.
- **Every prompt is a template** the user can change: a `PromptField` with its default in our defaults and its variables in a `*TemplateData`. No prompt from strings in a service. Do not name a variable after a
  SillyTavern macro (`persona`, `personality`, `description`, `scenario`, `date`, `time`...; the platform's `TemplateData` lists them): the platform swallows it.
- **Files go through the disk:** uploads, downloads, exports and imports are streams and temp files, never a whole file in memory. A file becomes a `Resource` with `ResourceService.saveFile`.
- **The HTTP API is documented:** the JSON Schemas and `openapi.yaml` are the source of truth and the records follow them. Change them together.
- **Tests** boot the real Spring config on SQLite with a fake model server: no network, no key. Run the classes you touched, not the whole suite.

## Trying the real model

`java ../marginalia/tools/LocalLlm.java --base https://llm.en-circle.com/v1 --model "openai/unsloth|gemma-4-31b-it-Q4-MTP-MM" ...` sends a prompt to the user's model server with the key from Marginalia's database
(never printed). It is the user's choice for tests here. One request runs at a time on that server, for all applications.

## Mind the prompt cache

The model server reuses a prompt only up to the first token that differs.

- Function names, descriptions and schemas are the same in every turn: no time, count or list that changes in them. Offer the same functions and let one fail with a message.
- What changes goes late: into the new message or a function's result. Stored history is rebuilt the same way every turn. The block of a persona's other chats is a snapshot, renewed seldom.
- When a turn is slow, compare two turns in the prompt history.

## Never commit

- Avatars and their files (`.vrm`, `.fbx`, `.joim`, textures, snapshots, converted outputs): purchased ones are for local tests only. Never upload or paste them. Do not add adult content from avatar
  packages to anything.
- API keys, tokens, the APNs key. Never print or log them. Model ids and keys are settings, never in code.

## Machine

- The internal disk is nearly full: big files go to `/Volumes/Annex` (may not be mounted: check first).
- Downloads over about 100 MB need the user's approval first, with name, source and size. Ordinary build dependencies do not.

## Other

- Plain, short sentences in docs. `git add` new files by path; commit or push only when the user asks.
- **Docs are part of the feature:** user and developer pages are written before it is reported done. A manual says how it works now, not what changed.
