# Install the server

SpicyChat runs in a Docker container and keeps everything in one folder of the host. The language, speech and image models run elsewhere: they are servers you point SpicyChat at.

You need:

- Docker with Docker Compose, on Linux, a Mac or Windows. An x86-64 computer, if 3D models are to be converted ([below](#converting-3d-models)).
- About 1 GB of memory, and 4 GB more while a 3D model is converted. A photo a persona sends of herself takes about 500 MB for some seconds.
- A language model: a server that speaks the OpenAI API (llama.cpp, Ollama, LM Studio...), or an account with a provider.
- For phones outside your home network, and for notifications in the browser: a domain and a reverse proxy with HTTPS.

## Install

```sh
git clone --recurse-submodules https://github.com/Enerccio/spicychat.git
cd spicychat
docker compose up -d
```

This takes the ready image. To build it from the checkout instead, use `docker compose up -d --build`.

`docker-compose.yml` is all the server needs of the checkout: with the ready image you may copy it into an empty folder.

The server listens on port 8100, on that computer only. Open `http://localhost:8100`.

1. **Make the first user.** An empty server asks for a name and a password. This user is the administrator.
2. **Add a model:** *Models* → *Text Models* → *Add model*: the address of its server, its key if it has one, and the name of the model.
3. **Choose it:** *User Settings* → *General* → *Model*.
4. **Make a persona:** the tab *Personas*, [with the wizard or by hand](personas.md). A click on her card opens the chat.

Then, if you like: [the iPhone app](phone.md), [video chat](video-chat.md), [personas who write first](wake-ups.md).

## Settings

They are in `docker-compose.yml`. Apply a change with `docker compose up -d`.

| Setting | What it does |
|---|---|
| `ports` | `127.0.0.1:8100:8080` is for this computer and a reverse proxy on it. `8100:8080` opens it to your network |
| `volumes` | `./data` is the data folder |
| `-Xmx1g` | the most memory for the server. Raise it when many large 3D models are used at once |
| `SPICYCHAT_EXTENSIONS` | what to install of `anthropic`, `google-genai`, `grok` (providers of models), `name-provider`, `name-generator`, `place-provider` ([names and places](personas.md#names-and-places) for the wizards and personas) and `prompt-history` (a log of what the models were sent). They are kept at the server's version |
| `SPICYCHAT_API_PUBLIC_URL` | the address from outside, for pairing phones. Set it behind a proxy |
| `SPICYCHAT_TRUSTED_PROXIES` | the proxies whose word about the address of a visitor is taken. The value in the file fits a proxy on the same computer |
| `SPICYCHAT_ALLOW_PERSISTENT_LOGIN` | `false` hides *Save login* |
| `SPICYCHAT_SESSION_COOKIE`, `SPICYCHAT_COOKIE_NAMESPACE` | names of the cookies, to run two SpicyChat servers on one host |

Never set `SPICYCHAT_API_NO_AUTH` on a server: it opens the API to everybody.

**A model server on the same computer** has the address `http://host.docker.internal:<port>`: inside the container, `localhost` is the container. The model server must listen on more than `127.0.0.1`.

## HTTPS

Passwords and keys can be read on the way over plain HTTP. Put a reverse proxy with HTTPS in front of the server before you use it over the internet. It must pass WebSockets, not hold back answers, and allow large uploads.

Caddy does the first two by itself:

```
chat.example.com {
    request_body {
        max_size 1GB
    }
    reverse_proxy localhost:8100
}
```

nginx:

```nginx
server {
    listen 443 ssl;
    server_name chat.example.com;

    ssl_certificate     /etc/letsencrypt/live/chat.example.com/fullchain.pem;
    ssl_certificate_key /etc/letsencrypt/live/chat.example.com/privkey.pem;

    client_max_body_size 1g;

    location / {
        proxy_pass http://127.0.0.1:8100;
        proxy_http_version 1.1;
        proxy_set_header Upgrade $http_upgrade;
        proxy_set_header Connection "upgrade";
        proxy_set_header Host $host;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
        proxy_buffering off;
        proxy_read_timeout 1h;
    }
}
```

Then set `SPICYCHAT_API_PUBLIC_URL=https://chat.example.com`.

## Converting 3D models

A `.vrm` model works as it is. Other models and animation clips are converted with Blender, which is in the image for x86-64. Blender is not made for Linux on ARM, so on a Mac with Apple silicon or a Raspberry Pi the
image has none and a conversion says so. A finished `.joim` file, converted on another server, can be uploaded everywhere.

## Photos of the personas

A persona with a 3D body can [send photos of herself](chat.md#photos). The server draws them with a browser that is in the image, for x86-64 and ARM; it runs only while a photo is taken and opens nothing on the internet. There is nothing to
set up. When she says that her camera does not work, the log of the server has the reason.

## Backup

Back up the whole folder `data`, with the server stopped:

```sh
docker compose stop
cp -a data /path/to/backup
docker compose start
```

`secret.key` in it decrypts the stored keys: a database without it loses them. Administration → *Database Backups* also copies the database while the server runs, by hand or on a schedule. Those copies are inside `data`, so
take them off the computer too.

## Update

Make a backup first. With the ready image:

```sh
docker compose pull
docker compose up -d
```

From the checkout, `./rebuild.sh` pulls the newest version, builds it while the old one runs, and restarts. It does nothing when there is nothing new; `--force` builds anyway, `--stop-first` stops the server before the build to
save memory.

The page Administration → *Update* can start that too. Set it up once in the checkout, on Linux with systemd: `sudo tools/update-watcher/install.sh`. Without systemd, run `tools/update-watcher/watch.sh` every minute from cron
as root. The watcher runs `rebuild.sh` of the checkout, so only you should be able to write there.

## When something is wrong

- `docker compose logs -f spicychat` shows the log.
- `docker ps` says *healthy* when the server runs and its database answers. `http://localhost:8100/health` says the same to a monitoring program.
- **The page does not load after the first start:** it takes up to two minutes.
- **A model on the same computer is not reached:** see `host.docker.internal` above.
