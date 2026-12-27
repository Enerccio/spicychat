# Packaging and releases

## The image

`Dockerfile` builds everything from source: the platform and the core from the submodules, the WAR with the production frontend, the extensions. The WAR runs in Jetty as the user `jetty`; `docker-entrypoint.sh` starts as root only to
give the data folder to that user.

- **Extensions** are in `/opt/spicychat/extensions`. The entrypoint copies those named in `SPICYCHAT_EXTENSIONS` into the data folder at every start and takes out their other versions, so they always fit the server. One that
  the administrator stopped stays stopped.
- **Blender** with the VRM add-on, and ffmpeg, are installed before the WAR, so these layers stay cached. `--build-arg WITH_BLENDER=false` and `WITH_FFMPEG=false` leave them out. The version of Blender is the one the core's
  scripts were tried with. There is none on ARM.
- **The camera** for the photos of the personas: the stage `camera` builds the page of the core and loads Playwright's build of a Chromium without a window (`PLAYWRIGHT_VERSION`), for both architectures. The runtime stage adds its
  libraries, checks that none is missing and that it draws with WebGL on the processor. `--build-arg WITH_CAMERA=false` leaves it out. See [personas](personas.md).
- `.git` is part of the build, for the commit that Administration → Update shows. It does not get into the image.

A new module of the reactor needs its folder in the stages `poms` and `builder`.

## Workflows

| Workflow | What it does |
|---|---|
| `test.yml` | the tests of the core and the server; the iPhone app: whether the Swift types follow the schemas, the Swift tests, a build for the Simulator |
| `server.yml` | the WAR and the extensions; the image for x86-64 and ARM, each started with all extensions until `/health` answers; then published |

Images go to `ghcr.io/enerccio/spicychat`: `edge` from `master`, and `<version>`, `<major>.<minor>` and `latest` from a tag.

## A release

Push a tag `v<major>.<minor>.<patch>`. `tools/version_from_tag.sh` gives its version to the POMs of the application in the build, not to the libraries. The WAR and the extensions are attached to the GitHub release.

`V1__spicychat.sql` is frozen, since servers have databases made from it: every change of the schema is a new migration.
