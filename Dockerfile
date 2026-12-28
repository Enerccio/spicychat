# Stages: poms (the POMs alone, for the cache of the libraries), builder (the platform and the core from their submodules and the server, built into
# the WAR with the production frontend bundle), extensions (the extensions that come with SpicyChat, as JARs), camera (what draws the photos of the
# personas) and runtime (the image, the default target, so it must stay the last stage). Build from the repository root, with the submodules checked out (git clone --recurse-submodules, or
# git submodule update --init).

# Only the POMs of the reactor, in their folders: the builder downloads the libraries before it copies any source, so that layer is rebuilt only when a
# POM changes. A COPY can't keep the folders of a wildcard without BuildKit, hence a stage of its own; its result is the same files as long as the POMs
# are the same, so the COPY --from below stays cached.
FROM alpine:3 AS poms

COPY pom.xml /build/pom.xml
COPY llm-vaadin-commons /build/llm-vaadin-commons
COPY llm-vaadin-commons-extensions /build/llm-vaadin-commons-extensions
COPY joi-core /build/joi-core
COPY spicychat-server /build/spicychat-server
COPY spicychat-extensions /build/spicychat-extensions
RUN find /build -mindepth 2 -type f ! -name pom.xml -delete \
    && find /build -mindepth 1 -depth -type d -empty -delete

FROM maven:3.9-eclipse-temurin-25 AS builder

WORKDIR /build

# Cache dependencies: the libraries and Maven plugins of the whole reactor. What go-offline can't see (what a Maven plugin loads while it runs, Node.js
# and the npm packages of the frontend) is downloaded by the builds below. An empty llm-vaadin-commons or joi-core means the submodules were not
# checked out.
COPY --from=poms /build /build
RUN mvn dependency:go-offline -B -f /build/pom.xml

# The sources, then the WAR: one run of the reactor builds the platform, the core and the server (-am). Tests are skipped; test.yml runs them. install,
# not just package: the extensions stage finds the JAR of the platform in the local Maven repository. The frontend tooling (node_modules, Node.js in
# ~/.vaadin, the npm cache) is deleted in the same step, so it never gets into a layer.
COPY llm-vaadin-commons/protocol/src ./llm-vaadin-commons/protocol/src
COPY llm-vaadin-commons/src ./llm-vaadin-commons/src
COPY joi-core/protocol/src ./joi-core/protocol/src
COPY joi-core/src ./joi-core/src
COPY spicychat-server/src ./spicychat-server/src
# the commit the build is made from (git.properties, shown by Administration -> Update); the builder stage only, never in the image
COPY .git ./.git
RUN mvn install -B -DskipTests -Pproduction -f /build/pom.xml -pl spicychat-server -am \
    && mkdir /war && cp spicychat-server/target/spicychat-server-*.war /war/ROOT.war \
    && find "$HOME/.m2/repository/io/github/enerccio/spicychat-server" -name '*.war' -delete \
    && rm -rf spicychat-server/node_modules "$HOME/.vaadin" "$HOME/.npm" "$HOME/.cache"

# The extensions that come with SpicyChat: the model providers Anthropic Claude, Google Gemini and xAI Grok, the names and places, and the prompt history. The JARs are in the
# image, but the server loads only those in the extensions folder of the data folder: the entrypoint copies the ones named in SPICYCHAT_EXTENSIONS.
# One Maven run, not in parallel (-T): the AspectJ weaving of a thread per CPU runs out of heap.
FROM builder AS extensions

COPY llm-vaadin-commons-extensions/anthropic/src ./llm-vaadin-commons-extensions/anthropic/src
COPY llm-vaadin-commons-extensions/google-genai/src ./llm-vaadin-commons-extensions/google-genai/src
COPY llm-vaadin-commons-extensions/grok/src ./llm-vaadin-commons-extensions/grok/src
COPY llm-vaadin-commons-extensions/name-generator/src ./llm-vaadin-commons-extensions/name-generator/src
COPY llm-vaadin-commons-extensions/name-provider/src ./llm-vaadin-commons-extensions/name-provider/src
COPY llm-vaadin-commons-extensions/place-provider/src ./llm-vaadin-commons-extensions/place-provider/src
COPY llm-vaadin-commons-extensions/prompt-history/src ./llm-vaadin-commons-extensions/prompt-history/src
RUN mkdir /jars \
    && mvn package -B -Dmaven.test.skip=true -f /build/pom.xml -pl llm-vaadin-commons-extensions/anthropic,llm-vaadin-commons-extensions/google-genai,llm-vaadin-commons-extensions/grok,llm-vaadin-commons-extensions/name-generator,llm-vaadin-commons-extensions/name-provider,llm-vaadin-commons-extensions/place-provider,llm-vaadin-commons-extensions/prompt-history \
    && for name in anthropic google-genai grok name-generator name-provider place-provider prompt-history; do mkdir "/jars/$name" && cp llm-vaadin-commons-extensions/$name/target/*.jar "/jars/$name/"; done

# What draws the photos a persona sends of herself: the page of the core (joi-core/renderer, photo.html) and a Chromium without a window to open it in.
# The browser is Playwright's build of it, which there is for x86_64 and arm64 (Ubuntu's package is a snap, which a container can't run).
FROM node:24-bookworm-slim AS camera

ARG PLAYWRIGHT_VERSION=1.66.1
WORKDIR /build/renderer
RUN PLAYWRIGHT_BROWSERS_PATH=/browsers npx --yes playwright@${PLAYWRIGHT_VERSION} install --only-shell chromium \
    && shell="$(find /browsers -type f \( -name chrome-headless-shell -o -name headless_shell \) | head -n1)" \
    && test -n "$shell" \
    && mv "$(dirname "$shell")" /opt/chromium \
    && ln -s "$(basename "$shell")" /opt/chromium/browser
COPY joi-core/renderer/package.json joi-core/renderer/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY joi-core/renderer ./
COPY joi-core/src/main/resources/META-INF/frontend /build/src/main/resources/META-INF/frontend
RUN npm run build:photo && mv dist-photo /opt/photo-page

FROM jetty:12-jdk25-eclipse-temurin AS runtime

# first, before anything that changes with the source (the WAR): this layer stays cached over normal deploys
USER root
# ffmpeg is optional: the server uses it for the speech of Higgs Audio (flac) and for mp3 of a wav, and works without
# it. Build without it with --build-arg WITH_FFMPEG=false
ARG WITH_FFMPEG=true
RUN if [ "$WITH_FFMPEG" = "true" ]; then \
        apt-get update && apt-get install -y --no-install-recommends ffmpeg && rm -rf /var/lib/apt/lists/*; \
    fi

# Blender, headless, with the "VRM format" add-on: the server converts the user's 3D models and animation clips with it (the
# scripts convert_avatar.py and convert_animation.py run in `blender -b`). The official build is the one from blender.org
# (checked against the sha256 it publishes), version BLENDER_VERSION: use the version the scripts were tried with. It is
# built for x86_64 only: on another architecture (an Apple silicon host) the image is made without it and says so;
# build for x86_64 there with --platform linux/amd64 (emulated, slow). Without it the conversions fail and an upload of
# finished models (.joim) still works. The add-on is installed from extensions.blender.org into the user folder of
# Blender (BLENDER_USER_RESOURCES, the name Blender reads: with any other name it uses the home folder of whoever runs it, and the
# server, which runs as jetty, would not find what root installed), which the jetty user owns; the check runs as jetty, as the server does. Build without Blender (about 1 GB smaller) with
# --build-arg WITH_BLENDER=false
ARG WITH_BLENDER=true
ARG BLENDER_VERSION=5.2.1
ENV BLENDER_USER_RESOURCES=/opt/blender-user
RUN if [ "$WITH_BLENDER" != "true" ]; then \
        echo "Blender is left out (WITH_BLENDER=$WITH_BLENDER)"; \
    elif [ "$(uname -m)" != "x86_64" ]; then \
        echo "WARNING: blender.org builds Blender for Linux on x86_64 only, this image is $(uname -m): it has no Blender"; \
    else \
        set -e; \
        apt-get update && apt-get install -y --no-install-recommends curl ca-certificates xz-utils \
            libx11-6 libxext6 libxi6 libxxf86vm1 libxfixes3 libxrender1 libxkbcommon0 libsm6 libice6 \
            libgl1 libegl1 libwayland-client0 libwayland-cursor0 libwayland-egl1 libdecor-0-0 \
        && rm -rf /var/lib/apt/lists/*; \
        series="${BLENDER_VERSION%.*}"; \
        base="https://download.blender.org/release/Blender${series}"; \
        archive="blender-${BLENDER_VERSION}-linux-x64.tar.xz"; \
        curl -fsSL -o "/tmp/${archive}" "${base}/${archive}"; \
        expected="$(curl -fsSL "${base}/blender-${BLENDER_VERSION}.sha256" | awk -v f="${archive}" '$2 == f {print $1}')"; \
        test -n "$expected"; \
        echo "${expected}  /tmp/${archive}" | sha256sum -c -; \
        mkdir /opt/blender && tar -xJf "/tmp/${archive}" -C /opt/blender --strip-components=1 && rm "/tmp/${archive}"; \
        ln -s /opt/blender/blender /usr/local/bin/blender; \
        if ldd /opt/blender/blender | grep "not found"; then echo "Blender misses libraries"; exit 1; fi; \
        mkdir -p "$BLENDER_USER_RESOURCES"; \
        blender --online-mode -b --factory-startup --command extension install --sync --enable vrm; \
        chown -R jetty:jetty "$BLENDER_USER_RESOURCES"; \
        setpriv --reuid=jetty --regid=jetty --init-groups blender -b --factory-startup --python-expr "import os, bpy, addon_utils; bpy.ops.wm.read_factory_settings(use_empty=True); m = addon_utils.enable('bl_ext.blender_org.vrm', default_set=True); assert os.path.realpath(bpy.utils.resource_path('USER')).startswith(os.path.realpath(os.environ['BLENDER_USER_RESOURCES'])), bpy.utils.resource_path('USER'); assert m is not None and hasattr(bpy.types.Armature, 'vrm_addon_extension'); print('VRM add-on ok')" | grep "VRM add-on ok"; \
    fi

# The Chromium of the camera stage with the libraries it needs. It runs for a photo only, about 4 seconds and some 500 MB of memory, and opens nothing but the
# server's own page; its own sandbox needs rights a container does not have (--no-sandbox). The check draws with WebGL on the processor, as a photo does,
# and runs as jetty. Build without it (about 250 MB smaller, personas send no photos) with --build-arg WITH_CAMERA=false
ARG WITH_CAMERA=true
ENV JOI_BROWSER=/opt/chromium/browser JOI_BROWSER_ARGS=--no-sandbox JOI_PHOTO_PAGE=/opt/photo-page
COPY --from=camera /opt/chromium /opt/chromium
COPY --from=camera /opt/photo-page /opt/photo-page
RUN if [ "$WITH_CAMERA" != "true" ]; then \
        rm -rf /opt/chromium /opt/photo-page; echo "The camera is left out (WITH_CAMERA=$WITH_CAMERA)"; \
    else \
        set -e; \
        apt-get update && apt-get install -y --no-install-recommends libnss3 libnspr4 libdbus-1-3 libatk1.0-0t64 libatk-bridge2.0-0t64 libatspi2.0-0t64 \
            libglib2.0-0t64 libexpat1 libx11-6 libxcb1 libxcomposite1 libxdamage1 libxext6 libxfixes3 libxrandr2 libgbm1 libxkbcommon0 libasound2t64 \
        && rm -rf /var/lib/apt/lists/*; \
        if ldd /opt/chromium/browser | grep "not found"; then echo "Chromium misses libraries"; exit 1; fi; \
        setpriv --reuid=jetty --regid=jetty --init-groups timeout 60 /opt/chromium/browser --headless --no-sandbox --disable-dev-shm-usage --user-data-dir=/tmp/camera-check \
            --use-angle=swiftshader --enable-unsafe-swiftshader --dump-dom \
            "data:text/html,<p id=p></p><script>p.textContent='webgl:'+!!document.createElement('canvas').getContext('webgl2')</script>" | grep "webgl:true"; \
        rm -rf /tmp/camera-check; \
    fi

USER jetty
WORKDIR $JETTY_BASE

RUN java -jar "$JETTY_HOME/start.jar" --create-startd \
    --add-modules=server,http,ee11-deploy,ee11-websocket-jakarta,ee11-webapp,ee11-jsp

COPY --from=extensions /jars /opt/spicychat/extensions
COPY --from=builder /war/ROOT.war $JETTY_BASE/webapps/ROOT.war

USER root
RUN mkdir -p /var/spicychat/data && chown -R jetty:jetty /var/spicychat
# no COPY --chmod: it needs BuildKit, which the classic builder lacks
COPY docker-entrypoint.sh /usr/local/bin/spicychat-entrypoint.sh
RUN chmod 755 /usr/local/bin/spicychat-entrypoint.sh

# the data folder: the database, the key of the stored secrets, the uploaded files (the compose file mounts it)
ENV SPICYCHAT_DATA=/var/spicychat/data

# starts as root to fix the owner of the data folder (a bind mount created by Docker is owned by root), then runs
# Jetty as jetty, see docker-entrypoint.sh
EXPOSE 8080

# healthy when /health answers 200 (the application is up and the database answers); the image has no curl, so bash opens
# the socket. Vaadin takes a while to start, hence the long start period
HEALTHCHECK --interval=30s --timeout=5s --start-period=120s --retries=3 \
    CMD bash -c 'exec 3<>/dev/tcp/127.0.0.1/8080 && printf "GET /health HTTP/1.0\r\nHost: localhost\r\n\r\n" >&3 && head -n1 <&3 | grep -q "HTTP/1\.. 200"' || exit 1

ENTRYPOINT ["/usr/local/bin/spicychat-entrypoint.sh"]
CMD ["java", "-jar", "/usr/local/jetty/start.jar"]
