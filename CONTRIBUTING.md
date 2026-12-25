# Contributing

Thanks for helping out! Bug reports, fixes and new Minecraft version ports are all welcome. For bigger changes, open an issue first so we can talk it through before you sink a weekend into it.

## Layout

| Path | What's in it |
|---|---|
| `common/` | All mod logic: sync manager, options codec, HTTP client, Mojang auth, UI screens, mixins |
| `fabric/`, `neoforge/`, `forge/` | Thin loader entry points |
| `versions/{mc}/gradle.properties` | Per-Minecraft-version properties (loader and API versions), shared by every loader |
| `server/` | The sync server: Node.js, Fastify, SQLite |
| `buildSrc/` | Shared Gradle build logic |

## Building the mod

You need JDK 25 or newer to run Gradle. Each Minecraft version targets its own Java release, and Gradle downloads the right toolchain for you.

```sh
./gradlew buildAll                      # every version of every loader
./gradlew :fabric:26.4:build            # one jar
./gradlew :fabric:26.4:runClient        # dev client
```

### Multiple Minecraft versions

Versions are handled by [Stonecutter](https://stonecutter.kikugie.dev/). Each supported Minecraft version is a Gradle subproject of each loader, like `:fabric:26.4`. There's one set of sources, and version-specific code is marked with Stonecutter comments:

```java
//? if >=1.21.9 {
return SharedConstants.getCurrentVersion().name();
//?} else {
/*return SharedConstants.getCurrentVersion().getName();
*///?}
```

The sources in `{loader}/src/` are always for the *active* version (set in `stonecutter.gradle`). After switching versions, run the `Reset active project` task before committing.

To add a Minecraft version:

1. Create `versions/{mc}/gradle.properties` with that version's properties. The `loaders` line decides which loaders get a jar; Gradle and CI both read it.
2. If it's a Forge version, copy `forge/versions/1.20.1/` for it too (that's the mixin refmap).
3. Port whatever broke, using Stonecutter comments.

Most entries cover a few neighboring releases. The version ranges in the properties file say which, and the gates have to hold for all of them, so start the oldest one at least once.

Forge builds for 1.17.1 up to 1.20.1. ModDevGradle's legacy Forge support stops there, and NeoForge covers everything newer.

Screens go through a few small helpers, because the older versions lack half of what they need: `Texts` for components, `Buttons` for buttons and tooltips, `BaseScreen` for the background, and `ui/compat/` with stand-ins for the vanilla layout classes from before 1.19.4.

## Running the server

You need Node 22 or newer.

```sh
cd server
npm install
AUTH_DISABLED=true npm run dev    # dev server on :8080, skips the Mojang check
npm test                          # API tests
```

Dev clients use `http://localhost:8080` as their server automatically, and skip the Mojang `joinServer` call since they have no real token. That's why the dev server needs `AUTH_DISABLED=true`. The server refuses to start with that flag when `NODE_ENV=production`, so it can't end up live by accident.

To try the full stack (Caddy, logs, dashboard), follow [server/README.md](server/README.md) with `DOMAIN=localhost`.

## Things that have to stay in step

- **Database migrations only add.** During a deploy the old and new server versions share the database for a few seconds, so the old code has to keep working. Add columns and tables freely; rename or drop things one release later, once nothing reads them. Migrations live in `server/src/db.ts`.
- **Protocol version.** When the mod starts needing a new server endpoint, bump `PROTOCOL_VERSION` in both `common/.../Constants.java` and `server/src/version.ts`. Clients warn when the server they talk to is older.
- **Option renames between Minecraft versions** go in `server/src/translations.ts`, not in the mod, so older mod builds keep working without an update.
- **User-Agent.** The mod sends `UniversalSettings/<version> (<loader>; <mc>)` (`common/.../net/ClientInfo.java`), and the server's stats parse exactly that shape (`server/src/logging.ts`). Change both or neither.

## Pull requests

- Keep each one focused on one thing.
- Make sure it builds: `./gradlew buildAll` for the mod, `npm test` for the server. CI runs both.
- Explain what you tested, especially across Minecraft versions and loaders.
