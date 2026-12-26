# The application and its build

SpicyChat is a Vaadin Flow web application (a WAR, Java 25) on two libraries: the platform `llm-vaadin-commons` (users, models, inference, extensions) and the core `joi-core` (a character, her
conversation, memories, body and voice, and the pages of those).

## Modules

| Folder | What it is |
|---|---|
| `llm-vaadin-commons` | the platform, a submodule |
| `llm-vaadin-commons-extensions` | the platform's extensions, a submodule |
| `joi-core` | the core and its protocol, a submodule |
| `spicychat-server` | the application |
| `spicychat-extensions` | builds the extensions that come with it: model providers and the prompt history |

## What the application gives the core

The beans are in `META-INF/spring/services-config.xml` and `container-config.xml`; the core finds them by type.

- `SpicyFeatures` (`FeaturesProvider`): no privacy mode, one model for everything. The core then offers no function and no field for them.
- `SpicyDefaultsProvider` and `SpicyDefaults`: the built-in master template, personalities and moods. What they do not override is the core's.
- `SpicyLocalizationOverride`: the texts of the platform and the core as this application words them. Its own texts are the keys of `S_L`, in `SpicyLocalizationBundleEN`.
- `persistence.xml` lists every entity, of the platform and the core too. The tables are in `migration/V1__spicychat.sql`, and Hibernate checks them at the start.

## Settings

The data is in `~/.spicychat`, or the folder in `SPICYCHAT_DATA`. Settings of the application begin with `spicychat.` (as an environment variable `SPICYCHAT_`); those of the core with `joi.`. The session
cookie is `SPICYCHATSESSIONID`, so it can run beside Joi on one host.

## Build, run, test

```sh
export JAVA_HOME=~/Library/Java/JavaVirtualMachines/corretto-26.0.2.1/Contents/Home
mvn test -pl spicychat-server -am -Dtest=SpicyChatContextTest -Dsurefire.failIfNoSpecifiedTests=false
SPICYCHAT_DATA=/tmp/spicychat mvn -pl spicychat-server -am org.eclipse.jetty.ee11:jetty-ee11-maven-plugin:12.1.14:run -Djetty.http.port=8100
```

`-am` builds the libraries from the submodules. The page is `http://127.0.0.1:8100`; an empty database asks for the first user, an administrator. This way of running accepts API calls without
credentials, as the first administrator, so it is for development only.
