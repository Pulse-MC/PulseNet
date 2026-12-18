<div align="center">

<img src="https://github.com/Pulse-MC/PulseNet/blob/main/assets/banner.png?raw=true" alt="PulseNet Banner" width="100%">

# PulseNet
### The Heartbeat of High-Performance Networking - Fabric Edition by BorisShoes

**PulseNet** is a Fabric mod for measuring and trimming what a Minecraft server sends to its players. It is being rebuilt: this version measures, and changes nothing about how packets are sent.

[![Website](https://img.shields.io/badge/Website-pulsemc.dev-333333?style=for-the-badge&logo=google-chrome&logoColor=007bff)](https://pulsemc.dev)
[![Discord](https://img.shields.io/discord/1458504248215212145.svg?label=&logo=discord&logoColor=ffffff&color=403e3e&labelColor=5865F2&style=for-the-badge)](https://dsc.gg/Pulse-MC)

</div>

## Project Overview

PulseNet started as a Fabric port of the Pulse Paper fork, built around batching outgoing packets. Since Minecraft 1.20.2 the vanilla server batches packets per tick by itself, so that batching no longer gained anything and has been removed. What remains is the part that tells you what your server is actually sending, and a base for optimisations that are each measured before they ship.

On this version PulseNet sends every packet exactly as vanilla would.

---

## Installation

Drop PulseNet into your server's `mods/` folder alongside Fabric API. Clients do not need it.

**Requirements:**
* [Fabric Loader](https://fabricmc.net/) 0.20.1+
* [Fabric API](https://modrinth.com/mod/fabric-api)
* Minecraft 26.4
* Java 25+

PulseNet bundles BorisLib, which in turn bundles Polymer, sgui and the Server Translations API.

* Latest Builds: [https://modrinth.com/mod/pulsenet](https://modrinth.com/mod/pulsenet)

---

## Features

| Feature | Description |
| :--- | :--- |
| **Probe** | Measures each player's connection where things really happen: packets and bytes per packet type at the encoder, frames, bytes and flushes on the wire, tasks handed to the network threads, how long packets wait to be flushed, and how fast chunks load against the rate the client asks for. Results can be read in game or written to CSV. |
| **Feature switches** | Every optimisation PulseNet gains will have its own setting (`auto`, `on` or `off`) and a list of mods that already do the same job. On `auto` it turns itself off while one of those mods is installed. None is included yet. |
| **Hot-Reloadable Config** | Settings live in `config/pulse.properties` and can be changed in game (`/pulse config`, `/pulse reload`) with no restart. |

---

## Commands

| Command                           | Description                                              |
|:----------------------------------|:---------------------------------------------------------|
| `/pulse`                          | Displays the current PulseNet version.                   |
| `/pulse reload`                   | Reloads the configuration from disk.                     |
| `/pulse config`                   | View and modify all configuration settings in-game.      |
| `/pulse features`                 | Lists each feature and whether it is running, and why not. |
| `/pulse probe`                    | Shows measured traffic for the whole server.             |
| `/pulse probe top [bytes\|count]` | Shows the busiest packet types.                          |
| `/pulse probe player <player>`    | Shows measured traffic for one player.                   |
| `/pulse probe reset`              | Starts a new measurement window.                         |
| `/pulse probe dump [label]`       | Writes the window to a CSV in `pulsenet-probe/`.         |

### Config Commands
These adjust settings in `pulse.properties` without a restart. Add a value to set the setting, or leave it off to view the current one. `/pulse config reset <setting>` and `/pulse config resetAll` restore defaults.
* `/pulse config probeEnabled` When true, each player's connection is measured from the moment it connects. Changing this affects connections made afterwards. (default: true)

Settings from older versions are left in the file under "Unrecognized settings" and are not used.

---

## Permission Nodes
PulseNet uses Fabric API's permission API for command permissions, so it works with permission mods like LuckPerms. Each node has a fallback vanilla permission level for servers without a permissions mod.

### General
| Node | Default | Description |
|:-----|:--------|:------------|
| `pulsenet.pulse` | `ALL` | Access the `/pulse` base command (shows version) |
| `pulsenet.reload` | `GAMEMASTERS` | Reload the PulseNet config file |
| `pulsenet.features` | `GAMEMASTERS` | List features and their state |
| `pulsenet.probe` | `GAMEMASTERS` | View, reset and export measured traffic |

### Config
Config commands are generated per config value. The `<name>` below is the setting's name in lower case (e.g. `probeenabled`).

| Node | Default | Description |
|:-----|:--------|:------------|
| `pulsenet.config` | `GAMEMASTERS` | List all config values |
| `pulsenet.config.<name>.get` | `GAMEMASTERS` | Read a specific config value |
| `pulsenet.config.<name>.set` | `GAMEMASTERS` | Change or reset a specific config value |
| `pulsenet.config.reset_all` | `GAMEMASTERS` | Reset every config value |

---

### Try My Other Mods!
All server-side Fabric mods — no client installation required.

|                                                                                                                | Mod                      | Description                                                                                               | Links                                                                                                                                                                                                                                                                                                                                                                                                                                              |
|:--------------------------------------------------------------------------------------------------------------:|--------------------------|-----------------------------------------------------------------------------------------------------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| <img src="https://cdn.modrinth.com/data/9J7sCd3t/e6ce366187de25be0efc7ecc736fc27f05452888_96.webp" width="32"> | **Arcana Novum**         | Minecraft's biggest server-only full-feature Magic Mod! Adds powerful items, multiblocks and bosses!      | [![GitHub](https://img.shields.io/badge/GitHub-181717?logo=github&logoColor=white)](https://github.com/borisshoes/ArcanaNovum/) [![Modrinth](https://img.shields.io/badge/Modrinth-00AF5C?logo=modrinth&logoColor=white)](https://modrinth.com/mod/arcana-novum) [![CurseForge](https://img.shields.io/badge/CurseForge-F16436?logo=curseforge&logoColor=white)](https://www.curseforge.com/minecraft/mc-mods/arcana-novum)                        |
| <img src="https://cdn.modrinth.com/data/xHHbHfVj/c6c224a3d8068cfb9b054e2a03eb9704906dd8cb_96.webp" width="32"> | **Ancestral Archetypes** | A highly configurable, Origins-style mod that lets players pick a mob to gain unique abilities!           | [![GitHub](https://img.shields.io/badge/GitHub-181717?logo=github&logoColor=white)](https://github.com/borisshoes/AncestralArchetypes) [![Modrinth](https://img.shields.io/badge/Modrinth-00AF5C?logo=modrinth&logoColor=white)](https://modrinth.com/mod/ancestral-archetypes) [![CurseForge](https://img.shields.io/badge/CurseForge-F16436?logo=curseforge&logoColor=white)](https://www.curseforge.com/minecraft/mc-mods/ancestral-archetypes) |
| <img src="https://cdn.modrinth.com/data/QfXOzeIK/b35cbf33da842f170d0aa562033aaddc2a9ab653_96.webp" width="32"> | **Ender Nexus**          | Highly configurable /home, /spawn, /warp, /tpa and /rtp commands all in one, and individually disablable. | [![GitHub](https://img.shields.io/badge/GitHub-181717?logo=github&logoColor=white)](https://github.com/borisshoes/EnderNexus/) [![Modrinth](https://img.shields.io/badge/Modrinth-00AF5C?logo=modrinth&logoColor=white)](https://modrinth.com/mod/ender-nexus) [![CurseForge](https://img.shields.io/badge/CurseForge-F16436?logo=curseforge&logoColor=white)](https://www.curseforge.com/minecraft/mc-mods/ender-nexus-fabric-teleports)          |
| <img src="https://cdn.modrinth.com/data/Z63eULDV/dae01789d609498b8f1637ab31d8fe20b6108020_96.webp" width="32"> | **Fabric Mail**          | An in-game virtual mailbox system for sending packages and messages between online and offline players.   | [![GitHub](https://img.shields.io/badge/GitHub-181717?logo=github&logoColor=white)](https://github.com/borisshoes/fabric-mail/) [![Modrinth](https://img.shields.io/badge/Modrinth-00AF5C?logo=modrinth&logoColor=white)](https://modrinth.com/mod/fabric-mail) [![CurseForge](https://img.shields.io/badge/CurseForge-F16436?logo=curseforge&logoColor=white)](https://www.curseforge.com/minecraft/mc-mods/fabric-mail)                          |
| <img src="https://cdn.modrinth.com/data/u40ARaBc/028062616fc2fb729afdbdc697d60f93ff61a918_96.webp" width="32"> | **Fabric Trade**         | Adds /trade, a secure player-to-player trading interface.                                                 | [![GitHub](https://img.shields.io/badge/GitHub-181717?logo=github&logoColor=white)](https://github.com/borisshoes/fabric-trade/) [![Modrinth](https://img.shields.io/badge/Modrinth-00AF5C?logo=modrinth&logoColor=white)](https://modrinth.com/mod/fabric-trade) [![CurseForge](https://img.shields.io/badge/CurseForge-F16436?logo=curseforge&logoColor=white)](https://www.curseforge.com/minecraft/mc-mods/fabric-trade)                       |
| <img src="https://cdn.modrinth.com/data/WdlqG9Gd/a401b9bf08c33d85c907025d6689c657b5168508_96.webp" width="32"> | **Limited AFK**          | AFK detection and management with configurable kick thresholds for servers.                               | [![GitHub](https://img.shields.io/badge/GitHub-181717?logo=github&logoColor=white)](https://github.com/borisshoes/LimitedAFK/) [![Modrinth](https://img.shields.io/badge/Modrinth-00AF5C?logo=modrinth&logoColor=white)](https://modrinth.com/mod/limited-afk) [![CurseForge](https://img.shields.io/badge/CurseForge-F16436?logo=curseforge&logoColor=white)](https://www.curseforge.com/minecraft/mc-mods/limited-afk)                           |
| <img src="https://cdn.modrinth.com/data/klpvLefw/97afbda2e56c3f14e04d0f9e0e1fe99db6bd2f27_96.webp" width="32"> | **Links in Chat**        | Makes URLs posted in chat clickable.                                                                      | [![GitHub](https://img.shields.io/badge/GitHub-181717?logo=github&logoColor=white)](https://github.com/borisshoes/fabric-linksinchat/) [![Modrinth](https://img.shields.io/badge/Modrinth-00AF5C?logo=modrinth&logoColor=white)](https://modrinth.com/mod/links-in-chat) [![CurseForge](https://img.shields.io/badge/CurseForge-F16436?logo=curseforge&logoColor=white)](https://www.curseforge.com/minecraft/mc-mods/links-in-chat)               |

---

## Support and Contributions

PulseNet is an open-source project by PulseMC. We welcome contributions regarding Netty, Mixin, and protocol-level optimizations.

* Pulse Discord: [Join our community](https://dsc.gg/Pulse-MC)
* Boris's Discord: [Boris's Modding Discord](https://discord.gg/dTKPeNEg6r)
* Issues: [Report bugs on GitHub](https://github.com/Pulse-MC/PulseNet/issues)

---

<div align="center">
  <b>PulseNet: The Heartbeat of High-Performance Networking.</b>
</div>