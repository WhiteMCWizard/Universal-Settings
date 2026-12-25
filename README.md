# Universal Settings

Set up Minecraft once, and every install you own picks it up. Keybinds, video settings, sounds, your server list: all of it follows you across computers, launchers, instances and game versions.

A fresh instance pulls your settings the moment it launches. Change something on one PC, and the next time you start the game anywhere else, it's already there.

[Modrinth](https://modrinth.com/mod/universal-settings) · [CurseForge](https://www.curseforge.com/projects/1574203) · [Issues](https://github.com/WhiteMCWizard/Universal-Settings/issues)

## Features

- **Everything in `options.txt`** syncs: controls, video, audio, chat, accessibility, resource pack order, and more.
- **Your multiplayer server list**, shared across your whole account, per profile, or not at all.
- **Works across game versions.** Settings that got renamed between Minecraft versions are translated for you, so a 1.17.1 instance and a 26.4 instance can share one setup.
- **Profiles.** Keep a few named setups (say `default` and `laptop`) and pick which one each install uses.
- **Ignore what shouldn't sync.** Fullscreen, resolution, sound device and graphics API stay local by default. You can ignore any other setting on this install only, for one profile, or everywhere.
- **No accounts, no passwords.** The mod proves who you are with the same Mojang handshake you use to join multiplayer servers, so only you can read or change your settings.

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

One jar often covers a few neighboring versions, so go by the versions listed on the download, not the one in the file name.

Fabric needs [Fabric API](https://modrinth.com/mod/fabric-api). The mod is client-side only, so servers don't need it.

## Using it

Install it and launch the game. That's it.

- **First launch, nothing synced yet:** your current settings get uploaded as your `default` profile.
- **First launch on another install:** your synced settings are applied right away. If that install already has its own customized settings, you're asked once whether to keep them (they're uploaded as a new profile) or switch to the synced ones.
- **After that:** changes upload automatically. Every install loads the latest version when it starts, and a running game picks up changes from your other installs every few minutes.
- **Resource packs you don't have on one install** stay in your synced pack list, so that install doesn't remove them from your others.
- **Another Minecraft account on the same install** starts fresh with the first-launch steps above, so nothing carries over between accounts.

Everything else lives under **Options → Profiles** (top right of the options screen):

- switch, create, rename, duplicate and delete profiles, and choose your default
- **Ignored settings:** pick per setting whether it's *Synced*, ignored on this *Instance*, ignored for this *Profile*, or ignored for *All* (your whole account)
- **Server list:** *Account* (one list everywhere, the default), *Per profile*, or *Off*

Playing offline or in a cracked launcher? Syncing pauses for that session and your local settings are left alone.

Sync server down? You keep playing with your last synced settings, and anything you change uploads once the server is back. The game keeps checking every few minutes, so there's no need to restart.

## Privacy

Your settings are stored on a sync server so your installs can share them. By default that's the central server run by the mod author at `universalsettings.whitemcwizard.nl`.

- **What is stored:** your Minecraft username and UUID, the contents of your `options.txt`, your `servers.dat` (multiplayer server list), and your ignored-settings lists.
- **Your server list includes the address of every server you've saved.** If you'd rather not upload it, set **Server list** to **Off** under Options → Profiles → Ignored settings.
- **No secrets are stored.** The Mojang handshake never gives the sync server your password or launcher token.
- **Request logs.** The central server logs each request with your UUID, IP address and mod/Minecraft version, for debugging and usage statistics. Logs are kept for 30 days.
- **Deleting.** Deleting a profile in-game removes it from the server.

Rather keep your settings on your own hardware? [Run your own server](server/README.md) and point the mod at it.

## Using your own server

Set `serverUrl` in `config/universalsettings.json` in each instance:

```json
{
  "serverUrl": "https://settings.example.com"
}
```

How to run one is in [server/README.md](server/README.md). It's a single Docker Compose stack.

## Contributing

Bug reports and pull requests are welcome. [CONTRIBUTING.md](CONTRIBUTING.md) explains how the project is laid out, how to build every version, and how to run the mod against a local server.

## License

[MIT](LICENSE). Based on the [MultiLoader Template](https://github.com/jaredlll08/MultiLoader-Template).
