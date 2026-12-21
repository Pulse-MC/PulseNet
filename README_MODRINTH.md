<div align="center">

<img src="https://raw.githubusercontent.com/Pulse-MC/PulseNet/main/src/main/resources/assets/pulsenet/icon.png" alt="PulseNet" width="140">

# PulseNet

**Network performance for Fabric servers: fewer wake-ups, fewer socket writes and fewer packets.<br/>All Server-Sided; Players don't need any mods, and players who add it are sent even less.**

[![Minecraft Version](https://img.shields.io/modrinth/game-versions/C5TrjUEt?style=for-the-badge&label=Minecraft&color=E83A5C)](https://modrinth.com/mod/pulsenet/versions)
[![Server-side](https://img.shields.io/badge/Environment-Server--side-C65135?style=for-the-badge)](https://modrinth.com/mod/pulsenet/versions)
[![Client optional](https://img.shields.io/badge/Client-Optional-2D7FF9?style=for-the-badge)](https://modrinth.com/mod/pulsenet/versions)
[![Requires Fabric API](https://img.shields.io/badge/Requires-Fabric_API-DBD0B4?style=for-the-badge)](https://modrinth.com/mod/fabric-api)

[![Discord](https://img.shields.io/discord/1403978074550439966?style=for-the-badge&logo=discord&logoColor=white&label=Discord&color=5865F2)](https://discord.gg/dTKPeNEg6r)
[![Source](https://img.shields.io/badge/Source-GitHub-181717?style=for-the-badge&logo=github&logoColor=white)](https://github.com/Pulse-MC/PulseNet)
[![Donate](https://img.shields.io/badge/Support-Donate-EA4AAA?style=for-the-badge)](https://borisshoes.net/donate)

</div>

## Features
- **Cheaper sending.** Vanilla wakes a network thread and writes to the socket once for every packet sent outside the world tick. PulseNet queues those packets quietly and writes them together. With fifty players watching one particle animation, the server thread's work went from 89 ms a tick to 5 ms in testing.
- **Particles only where they are seen.** A player on the Decreased or Minimal particle setting is no longer sent the particles their client discards, and a player on a slow connection is not buried under particles they cannot receive in time.
- **Quieter mob crowds.** A packed pen of 80 animals went from about 40 KB a second per viewer to 9.5 KB, with the mobs drawn in the same places.
- **A network thread per player.** On a small host, one player loading chunks no longer holds up the other players who share their network thread.
- **More for players who install it too.** A client with PulseNet receives particle effects and small packets in a packed form: an altar animation went from 5.1 MB to 0.46 MB, and a field of animated display entities from 877 KB to 106 KB.
- **Three presets and a settings menu.** Run everything, run only what no player can tell from vanilla, or switch it all off. `/pulse gui` shows every optimization and setting in a chest menu.
- **Measures what your server sends.** Packets and bytes per packet type, per player and per mod, written to CSV on request. It can tell you which mod is behind the traffic.
- **Gets out of the way.** Works beside Krypton, VMP and Lithium, steps aside when another mod already does the same job, and never overwrites vanilla code that other mods hook.
- **Built for servers.** No client mods, settings that can be changed without a restart, and a permission node for every command.

## What It Changes
PulseNet never rewrites a packet and never changes the order packets arrive in. Every optimization has its own switch, and three presets switch them in groups.

| Optimization | Preset | What a player could notice |
|---|---|---|
| Lazy packet submission | `minimalImpact` | Nothing. Only how the network thread is woken changes. |
| One flush for sends outside the world tick | `minimalImpact` | Nothing. The same packets leave together a millisecond later at most. |
| Particle setting filter | `minimalImpact` | Nothing. A player on Decreased or Minimal is sent what their client would have kept. |
| A network thread per player | `minimalImpact` | Nothing. No packet is changed. |
| Particle runs | `minimalImpact` | Nothing. Only for clients with PulseNet. |
| Small-packet container | `minimalImpact` | Nothing. Only for clients with PulseNet. |
| Particle shedding for slow links | `maxPerformance` | A player whose connection is backed up sees no particles until it has caught up. |
| Mob velocity thinning | `maxPerformance` | The drift of the splash when an ordinary mob lands in water can be up to half a second out of date. |
| Pushed-mob pacing | `maxPerformance` | Mobs jostling in a packed pen are drawn a little later. |

A new install starts on `maxPerformance`, which runs everything. `minimalImpact` keeps only what no player can tell from vanilla, and `allDisabled` switches PulseNet off without removing it. The [GitHub page](https://github.com/Pulse-MC/PulseNet#optimizations) explains each optimization and what it measured.

## Getting Started
1. **Install it and start the server.** There is nothing to set up. A new install runs every optimization.
2. **See what is running.** `/pulse gui` opens the settings menu, and `/pulse features` lists the same in chat.
3. **Pick a preset if you want vanilla behavior to the letter.** `/pulse preset minimalImpact` keeps only the optimizations no player can notice.
4. **Look at your traffic.** `/pulse probe` shows what the server has sent, and `/pulse probe top` shows the busiest packet types.
5. **Find the mod behind it.** Turn on `/pulse config probeSources true`, wait a minute, and run `/pulse probe sources`.

## Server Setup
1. Install Fabric Loader and [Fabric API](https://modrinth.com/mod/fabric-api) on your server, then put the PulseNet jar in the `mods` folder. Every other library is bundled, and players do not need to install anything.
2. (Optional) Players can put the same jar in their own `mods` folder. On your server they are then sent particle effects and small packets in a packed form, and on any server they get `/pulseclient probe` to measure their own frame times and traffic.

PulseNet needs Minecraft 26.4 and Java 25. Version 2.0 is a rewrite, and settings from 1.x are no longer used.

## Need a Server?
[![RealisticNode Server Hosting](https://raw.githubusercontent.com/borisshoes/ArcanaNovum/main/non-mod-resources/realistic_node.png)](https://realisticnode.com/boris)

I've partnered with **[RealisticNode](https://realisticnode.com/boris)** for Minecraft server hosting. As someone with 15 years of Server Hosting experience, I can say they do everything right: You know exactly what hardware you are paying for, their dashboard is modern and their prices are fair. I put their Ryzen 9 9950X plan through hell with a group of friends and it held up. Use code **`BORIS`** at checkout for **10% off**.

*Disclaimer: I do earn a commission anytime someone uses my link and code, so if you are looking to host a server for you and your friends and you want to support my work, this is one way to do so.*

## Commands
* `/pulse gui` Opens the settings menu, with every preset, optimization and setting.
* `/pulse preset [<allDisabled|minimalImpact|maxPerformance>]` Shows the presets, or loads one.
* `/pulse features` Lists each optimization, whether it is running and why not if it is not.
* `/pulse clients` Says how many of the players online have PulseNet on their client.
* `/pulse probe` Shows measured traffic for the whole server.
* `/pulse probe top` and `/pulse probe player <player>` Show the busiest packet types, and one player's traffic.
* `/pulse probe sources [<mod>]` Shows which mods the packets came from.
* `/pulse probe dump [<label>]` Writes the measurements to a CSV.

Every setting can be viewed and changed in game with `/pulse config <setting>`, and every command has a Fabric API permission node with a vanilla permission level fallback.

The full reference is on GitHub: [commands](https://github.com/Pulse-MC/PulseNet#commands), [configuration](https://github.com/Pulse-MC/PulseNet#configuration) and [permission nodes](https://github.com/Pulse-MC/PulseNet#permission-nodes).

## Compatibility
Tested together with [Krypton](https://modrinth.com/mod/krypton), [VMP](https://modrinth.com/mod/vmp-fabric) and [Lithium](https://modrinth.com/mod/lithium). VMP already does lazy packet submission, so PulseNet leaves that one to VMP when both are installed. Packets still go through [Polymer](https://modrinth.com/mod/polymer), so server-side content mods keep working.

## Try My Other Mods!
All server-side Fabric mods — no client installation required.

| | Mod | Description | Links |
|:---:|---|---|---|
| <img src="https://cdn.modrinth.com/data/9J7sCd3t/e6ce366187de25be0efc7ecc736fc27f05452888_96.webp" alt="Arcana Novum" width="64"> | **Arcana Novum** | Minecraft's biggest server-side magic mod: powerful items, multiblock structures, custom bosses and deep lore. | [![GitHub](https://img.shields.io/badge/GitHub-181717?logo=github&logoColor=white)](https://github.com/borisshoes/ArcanaNovum) [![Modrinth](https://img.shields.io/badge/Modrinth-00AF5C?logo=modrinth&logoColor=white)](https://modrinth.com/mod/arcana-novum) [![CurseForge](https://img.shields.io/badge/CurseForge-F16436?logo=curseforge&logoColor=white)](https://www.curseforge.com/minecraft/mc-mods/arcana-novum) |
| <img src="https://cdn.modrinth.com/data/xHHbHfVj/c6c224a3d8068cfb9b054e2a03eb9704906dd8cb_96.webp" alt="Ancestral Archetypes" width="64"> | **Ancestral Archetypes** | A highly configurable, Origins-style mod that lets players pick a mob to gain unique abilities! | [![GitHub](https://img.shields.io/badge/GitHub-181717?logo=github&logoColor=white)](https://github.com/borisshoes/AncestralArchetypes) [![Modrinth](https://img.shields.io/badge/Modrinth-00AF5C?logo=modrinth&logoColor=white)](https://modrinth.com/mod/ancestral-archetypes) [![CurseForge](https://img.shields.io/badge/CurseForge-F16436?logo=curseforge&logoColor=white)](https://www.curseforge.com/minecraft/mc-mods/ancestral-archetypes) |
| <img src="https://cdn.modrinth.com/data/QfXOzeIK/b35cbf33da842f170d0aa562033aaddc2a9ab653_96.webp" alt="Ender Nexus" width="64"> | **Ender Nexus** | Highly configurable /home, /spawn, /warp, /tpa and /rtp commands all in one, and individually disablable. | [![GitHub](https://img.shields.io/badge/GitHub-181717?logo=github&logoColor=white)](https://github.com/borisshoes/EnderNexus/) [![Modrinth](https://img.shields.io/badge/Modrinth-00AF5C?logo=modrinth&logoColor=white)](https://modrinth.com/mod/ender-nexus) [![CurseForge](https://img.shields.io/badge/CurseForge-F16436?logo=curseforge&logoColor=white)](https://www.curseforge.com/minecraft/mc-mods/ender-nexus-fabric-teleports) |
| <img src="https://cdn.modrinth.com/data/Z63eULDV/dae01789d609498b8f1637ab31d8fe20b6108020_96.webp" alt="Fabric Mail" width="64"> | **Fabric Mail** | An in-game virtual mailbox system for sending packages and messages between online and offline players. | [![GitHub](https://img.shields.io/badge/GitHub-181717?logo=github&logoColor=white)](https://github.com/borisshoes/fabric-mail/) [![Modrinth](https://img.shields.io/badge/Modrinth-00AF5C?logo=modrinth&logoColor=white)](https://modrinth.com/mod/fabric-mail) [![CurseForge](https://img.shields.io/badge/CurseForge-F16436?logo=curseforge&logoColor=white)](https://www.curseforge.com/minecraft/mc-mods/fabric-mail) |
| <img src="https://cdn.modrinth.com/data/u40ARaBc/028062616fc2fb729afdbdc697d60f93ff61a918_96.webp" alt="Fabric Trade" width="64"> | **Fabric Trade** | Adds /trade, a secure player-to-player trading interface. | [![GitHub](https://img.shields.io/badge/GitHub-181717?logo=github&logoColor=white)](https://github.com/borisshoes/fabric-trade/) [![Modrinth](https://img.shields.io/badge/Modrinth-00AF5C?logo=modrinth&logoColor=white)](https://modrinth.com/mod/fabric-trade) [![CurseForge](https://img.shields.io/badge/CurseForge-F16436?logo=curseforge&logoColor=white)](https://www.curseforge.com/minecraft/mc-mods/fabric-trade) |
| <img src="https://cdn.modrinth.com/data/WdlqG9Gd/a401b9bf08c33d85c907025d6689c657b5168508_96.webp" alt="Limited AFK" width="64"> | **Limited AFK** | AFK detection and management with configurable kick thresholds for servers. | [![GitHub](https://img.shields.io/badge/GitHub-181717?logo=github&logoColor=white)](https://github.com/borisshoes/LimitedAFK/) [![Modrinth](https://img.shields.io/badge/Modrinth-00AF5C?logo=modrinth&logoColor=white)](https://modrinth.com/mod/limited-afk) [![CurseForge](https://img.shields.io/badge/CurseForge-F16436?logo=curseforge&logoColor=white)](https://www.curseforge.com/minecraft/mc-mods/limited-afk) |
| <img src="https://cdn.modrinth.com/data/klpvLefw/97afbda2e56c3f14e04d0f9e0e1fe99db6bd2f27_96.webp" alt="Links in Chat" width="64"> | **Links in Chat** | Makes URLs posted in chat clickable. | [![GitHub](https://img.shields.io/badge/GitHub-181717?logo=github&logoColor=white)](https://github.com/borisshoes/fabric-linksinchat/) [![Modrinth](https://img.shields.io/badge/Modrinth-00AF5C?logo=modrinth&logoColor=white)](https://modrinth.com/mod/links-in-chat) [![CurseForge](https://img.shields.io/badge/CurseForge-F16436?logo=curseforge&logoColor=white)](https://www.curseforge.com/minecraft/mc-mods/links-in-chat) |

## Support
Questions go to the [Discord](https://discord.gg/dTKPeNEg6r), and bug reports and suggestions go to [GitHub Issues](https://github.com/Pulse-MC/PulseNet/issues).

## Support My Work
PulseNet and all of my other mods are free and will stay that way. I make them in my spare time, so if they have been useful to you or your server and you would like to help keep development going, you can chip in at [borisshoes.net/donate](https://borisshoes.net/donate). Supporters get access to special skins in [Arcana Novum](https://modrinth.com/mod/arcana-novum), along with a special role and channel on the [Discord](https://discord.gg/dTKPeNEg6r). Every bit is always appreciated.

### AI Disclaimer
Unlike my other mods, AI was used in the research and development of these optimizations. You can trust that this mod is being held to the same high standards I have for all my published projects as far as quality and security go.

### Credits
PulseNet began as a Fabric port of Pulse, a Paper fork by the PulseMC team (Tizis and justc2t). I (BorisShoes) now maintain the whole project.

### License Notice
By using this project in any form, you hereby give your "express assent" for the terms of the license of this project, and acknowledge that I, BorisShoes, have fulfilled my obligation under the license to "make a reasonable effort under the circumstances to obtain the express assent of recipients to the terms of this License."
