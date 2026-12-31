<!-- Hero render: save over docs/images/hero.png (1920x1080, 16:9) and it shows up here by itself. -->
<p align="center">
  <img src="docs/images/hero.png" alt="Universal Settings" width="640">
</p>

<h1 align="center">Universal Settings</h1>

<p align="center">
  Set your settings once and never again
</p>

<p align="center">
  <a href="https://modrinth.com/mod/universal-settings"><b>Modrinth</b></a> ·
  <a href="https://www.curseforge.com/projects/1574203"><b>CurseForge</b></a> ·
  <a href="https://github.com/WhiteMCWizard/Universal-Settings/issues"><b>Issues</b></a> ·
  <a href="server/README.md"><b>Host your own server</b></a>
</p>

Sync your `options.txt` and `servers.dat` across all your installs without any logins or accounts.

<p align="center">
  <img src="docs/images/synced-toast.png" alt="The title screen with a &quot;Settings synced&quot; message in the corner" width="540">
</p>

## What it does

Syncs everything in `options.txt` (controls, video, audio, chat, accessibility, resource pack order) and `servers.dat` (server list, optional).

## Getting started

1. Download the latest version from [Modrinth](https://modrinth.com/mod/universal-settings) or [CurseForge](https://www.curseforge.com/projects/1574203). On Fabric you also need [Fabric API](https://modrinth.com/mod/fabric-api).
2. Launch the game.

It's client-side only, so the servers you play on don't need it.

**The first install** uploads its current settings as your `default` profile. **Every install after that** gets your synced settings right away. If one already has its own customized settings, it asks before touching anything:

<p align="center">
  <img src="docs/images/first-launch.png" alt="The first launch screen, asking whether to use the remote settings, keep the local ones, or decide later" width="540">
</p>

From then on, changes upload automatically. Every install loads the latest version when it starts, and a running game picks up changes from your other installs every few minutes.

### Profiles

Keep a few named setups and pick which one each install uses. You can create, rename, duplicate and delete them, and choose which one new installs start with.

<p align="center">
  <img src="docs/images/profiles.png" alt="The profiles screen, listing the profiles default, laptop and recording" width="540">
</p>

### Ignored settings

Settings you don't want to sync can be ignored:

| Choice | What happens |
|---|---|
| **Synced** | Syncs normally |
| **Instance** | Ignored on this install only |
| **Profile** | Ignored for the active profile, on every device |
| **All** | Ignored for your whole account |

The **Server list** button at the bottom switches between *Account* (one list everywhere, the default), *Per profile* and *Off*.

<p align="center">
  <img src="docs/images/ignored-settings.png" alt="The ignored settings screen, searching for &quot;distance&quot; and choosing what syncs for each setting" width="540">
</p>

## Supported versions

| Minecraft | Fabric | NeoForge | Forge |
|---|:-:|:-:|:-:|
| 1.17 - 1.17.1 | ✓ |  | ✓ (1.17.1) |
| 1.18 - 1.18.2 | ✓ |  | ✓ |
| 1.19 - 1.19.4 | ✓ |  | ✓ |
| 1.20 | ✓ |  |  |
| 1.20.1 | ✓ | ✓ | ✓ |
| 1.20.2 | ✓ | ✓ |  |
| 1.20.3 | ✓ |  |  |
| 1.20.4 - 1.20.6 | ✓ | ✓ |  |
| 1.21 - 1.21.11 | ✓ | ✓ |  |
| 26.1 - 26.1.2 | ✓ | ✓ |  |
| 26.2 | ✓ | ✓ |  |
| 26.3 | ✓ | ✓ |  |
| 26.4 - 26.4.1 | ✓ | ✓ |  |

## Cracked or offline installs

Cracked or offline installs don't have a Mojang account to authenticate with, so they can't use the default server. You can [host your own server](server/README.md#cracked-and-offline-players) with the account check turned off.

## Privacy

Your settings are stored on a sync server so your installs can share them. By default that's the central server run by me at `universalsettings.whitemcwizard.nl`.

- **What is stored:** your Minecraft username and UUID, the contents of your `options.txt`, your `servers.dat` (multiplayer server list), and your ignored-settings lists.
- **Your server list includes the address of every server you've saved.** If you'd rather not upload it, set **Server list** to **Off** under Options → Profiles → Ignored settings.
- **No secrets are stored.** The Mojang handshake never gives the sync server your password or launcher token.
- **Request logs.** The central server logs each request with your UUID, IP address and mod/Minecraft version, for debugging and usage statistics. Logs are kept for 30 days.
- **Deleting.** Deleting a profile in-game removes it from the server.

## Using your own server

Rather keep your settings on your own hardware? The server is a single Docker Compose stack, and [server/README.md](server/README.md) walks you through it. Then set `serverUrl` in `config/universalsettings.json` in each instance:

```json
{
  "serverUrl": "https://settings.example.com"
}
```

## Contributing

Bug reports and pull requests are welcome. [CONTRIBUTING.md](CONTRIBUTING.md) explains how the project is laid out, how to build every version, and how to run the mod against a local server.

## License

[MIT](LICENSE). Based on the [MultiLoader Template](https://github.com/jaredlll08/MultiLoader-Template).
