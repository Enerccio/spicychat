#!/bin/sh
# Runs as root only to make the data folder writable for the jetty user, then starts Jetty as jetty.
#
# The data folder is usually a bind mount (./data in docker-compose.yml). When Docker creates a missing ./data on a
# Linux host it is owned by root, and the bind mount hides the folder prepared in the image, so jetty couldn't write
# the database. Ownership is changed only when the folder isn't owned by jetty yet, so a large data folder (models,
# clips, speech) isn't walked on every start.
set -e

DATA_DIR="${SPICYCHAT_DATA:-/var/spicychat/data}"

# The extensions named in SPICYCHAT_EXTENSIONS (anthropic, google-genai, grok, name-generator, name-provider, place-provider, prompt-history), copied from the image at every start, so that they fit the
# server after an update. The JARs of other versions go; an extension the administrator stopped stays stopped (the flag file <jar>.STOPPED).
install_extensions() {
    for name in $(echo "${SPICYCHAT_EXTENSIONS:-}" | tr ',' ' '); do
        jar="$(ls "/opt/spicychat/extensions/$name/"*.jar 2>/dev/null | head -n 1)"
        if [ -z "$jar" ]; then
            echo "SPICYCHAT_EXTENSIONS: there is no extension $name, only: $(ls /opt/spicychat/extensions | tr '\n' ' ')" >&2
            continue
        fi
        folder="$DATA_DIR/extensions"
        mkdir -p "$folder"
        stopped=0
        for old in "$folder/$name"-[0-9]*.jar; do
            [ -e "$old" ] || continue
            [ -e "$old.STOPPED" ] && stopped=1
            rm -f "$old" "$old.STOPPED"
        done
        cp "$jar" "$folder/"
        [ "$stopped" = "0" ] || touch "$folder/$(basename "$jar").STOPPED"
    done
}

# the jetty image's own entrypoint (prepares the start command), run after this one
if [ -x /docker-entrypoint.sh ]; then
    set -- /docker-entrypoint.sh "$@"
fi

if [ "$(id -u)" = "0" ]; then
    mkdir -p "$DATA_DIR"
    jetty_uid="$(id -u jetty)"
    if [ "$(stat -c %u "$DATA_DIR")" != "$jetty_uid" ]; then
        echo "Changing owner of $DATA_DIR to jetty ($jetty_uid:$(id -g jetty))"
        chown -R jetty:jetty "$DATA_DIR"
    fi
    install_extensions
    chown -R jetty:jetty "$DATA_DIR/extensions" 2>/dev/null || true
    exec setpriv --reuid=jetty --regid=jetty --init-groups "$@"
fi

# started with another user (docker run --user / compose user:), the folder must already be writable for it
install_extensions
exec "$@"
