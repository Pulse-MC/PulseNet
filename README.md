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

PulseNet sends the same packets in the same order as vanilla. What it changes is what sending them costs: how often the server thread has to wake a network thread, and how many socket writes the packets take. With fifty players watching one particle animation, that took the server thread's work from 89 ms a tick to 5 ms in testing. Every change is measured in [docs/results/26.4](docs/results/26.4/many-players.md), and each can be switched off.

---

## Installation

Drop PulseNet into your server's `mods/` folder alongside Fabric API. Clients do not need it. A client that does have it gets its own probe, and a server with PulseNet can collect that client's numbers alongside its own.

**Requirements:**
* [Fabric Loader](https://fabricmc.net/) 0.20.1+
* [Fabric API](https://modrinth.com/mod/fabric-api)
* Minecraft 26.4
* Java 25+

PulseNet bundles BorisLib, which in turn bundles Polymer, sgui and the Server Translations API.

* Latest Builds: [https://modrinth.com/mod/pulsenet](https://modrinth.com/mod/pulsenet)

---

## Presets

Every optimisation is in one of two groups, and three presets switch them together. `/pulse preset <name>` loads one and saves it; `/pulse preset` shows which one you are on.

| Preset | What runs |
| :--- | :--- |
| `allDisabled` | Nothing. The server sends what vanilla sends, when vanilla sends it. For ruling PulseNet out when something looks wrong. |
| `minimalImpact` | Only what a player cannot tell from vanilla. For servers that want vanilla behaviour to the letter. |
| `maxPerformance` | Everything, including three optimisations a player might notice in some situation. **A new install starts here.** |

| Optimisation | Preset | What a player could notice |
| :--- | :--- | :--- |
| Lazy packet submission | minimalImpact | Nothing. The same packets in the same order, flushed at the same points; only how the network thread is woken changes. |
| One flush for the client-packet phase, before-tick sends and after-tick sends | minimalImpact | Nothing. The same packets in the same order, leaving together at the end of a stretch that lasts a millisecond at most. |
| Small-packet container | minimalImpact | Nothing. The client unpacks exactly the packets that went in. Only for clients with PulseNet. |
| Particle runs | minimalImpact | Nothing. Positions travel in steps of about a millimetre (1/1024 block). Only for clients with PulseNet. |
| Particle setting filter | minimalImpact | Nothing. A player on Decreased or Minimal is sent the share of particles their client would have kept, chosen with the client's own odds. |
| A network thread per player | minimalImpact | Nothing. No packet is changed. |
| Particle shedding for slow links | maxPerformance | A player whose connection is backed up sees no particles until it has caught up. |
| Mob velocity thinning | maxPerformance | The drift of the splash when an ordinary mob lands in water can be up to half a second out of date. |
| Pushed-mob pacing | maxPerformance | Mobs jostling in a packed pen are drawn a little later: 0.13 blocks from where the server has them on average, against 0.10. |

A preset sets the optimisations and nothing else: the probe and the numbers that tune a feature stay as they are. An optimisation that runs is put on `auto`, so it still steps aside for a mod that does the same job. You can still switch any one of them by itself afterwards with `/pulse config`.

## Features

| Feature | Description |
| :--- | :--- |
| **Probe** | Measures each player's connection where things really happen: packets and bytes per packet type at the encoder, frames, bytes and flushes on the wire, tasks handed to the network threads, how long packets wait to be flushed, and how fast chunks load against the rate the client asks for. Results can be read in game or written to CSV. |
| **Traffic by source** | Every other counter is by packet type, and a server-side mod sends vanilla packet types, so they cannot say which mod to look at. With `probeSources` on, a sample of the sends has its call stack read, and `/pulse probe sources` lists who asked for the packets: `arcananovum > borislib > minecraft:ServerLevel` is Arcana Novum calling BorisLib calling vanilla's `sendParticles`, `polymer-virtual-entity` is Polymer sending by itself, `minecraft:ServerEntity` is vanilla's own entity tracking. `/pulse probe sources <mod>` breaks one mod's sends down by which of its classes they came through. Sizes are estimates from each packet type's average, within 2% of the real total in testing. It reads at most `probeSourceSamples` stacks a second (100, about 14 microseconds each) however busy the server is, and costs nothing while off. A mod that queues packets for another mod to send later shows up as that other mod. |
| **Client probe** | On a client with PulseNet: frame times, how long each frame spends handling packets, what the network thread receives, how many particles are alive, and every chunk batch the client times. It works on any server. On a server with PulseNet, the server's probe commands reset and collect it too, so one command gives both ends of the same window. |
| **Bench scenarios** | Repeatable loads for the probe to measure: an idle player, an altar's worth of particles, a field of Polymer display entities, mobs walked in circles, mobs left to wander a roomy pen or packed into a small one, a player hitting and clicking, and teleports that reload the whole view. Each run sets its scene up at a test site, measures a fixed window on both ends, writes the CSVs and puts everything back. |
| **Lazy packet submission** | Vanilla hands every packet to a network thread as a task of its own, and each hand-over wakes that thread if it is asleep. With one player it rarely is. With many players spread over several network threads it nearly always is, and waking them becomes most of what the server thread does. PulseNet queues a packet that is not to be flushed yet without the wake-up; the flush that follows wakes the thread once. VMP does the same, and PulseNet leaves it to VMP when both are installed. Setting: `lazyPacketSubmission`. |
| **One flush for after-tick sends** | Vanilla holds flushes back while the world ticks, then goes back to one socket write per packet. Fabric's end-of-tick event comes after that, so everything a mod sends from it (a particle animation on a timer, for one) is written packet by packet. PulseNet keeps holding until the tick method returns and flushes once. In testing with one player, 81,600 particle packets went from 81,730 socket writes to 306, and the network thread's sending work fell by two thirds. It needs lazy packet submission (PulseNet's or VMP's) and turns itself off without it. Setting: `holdAfterTickFlushes`. |
| **One flush for before-tick sends** | The same as above for Fabric's start-of-tick event, which fires just before vanilla's hold begins. Setting: `holdBeforeTickFlushes`. |
| **One flush for the client-packet phase** | Replies sent while the server handles client packets, before the tick, are also written one by one in vanilla. A player's chunk view moves in that phase, so a teleport is several hundred single writes, and so is a row of chunks every time someone crosses a chunk border. PulseNet flushes once when the phase ends, or after 1 ms if the phase is long. A teleport's 473 writes become one, and in a crowd so does every swing and hit each player is told about. It needs lazy packet submission too. Setting: `holdPacketPhaseFlushes`. |
| **Particle setting filter** | A client on the Decreased particle setting throws away a third of the particles it is sent, and one on Minimal nearly all of them. Vanilla sends them anyway. PulseNet makes the same draw on the server and sends only what the client would have shown, marked so the client does not thin it again. In testing a Decreased player was sent a third less and saw the same number of particles; a Minimal player was sent none. Setting: `particleSettingFilter`. |
| **Particle shedding for slow links** | A particle-heavy scene can be half a megabyte a second to each viewer. On a link that cannot carry it, everything else the player is sent queues up behind the particles until they time out. When a player's connection has been backed up for a quarter of a second, PulseNet stops sending them particles until it has caught up. In testing a slow connection's queue stayed near 0.5 MB where vanilla's reached 21.5 MB in twenty seconds. Not part of `minimalImpact`. Settings: `shedParticlesWhenBackedUp`, `backlogShedKilobytes`. |
| **Particle runs** (needs PulseNet on the client) | An effect drawn one particle packet per point repeats the same 36 bytes of particle type, colour and settings for every point. To a client with PulseNet, a run of such packets goes as one, with each further point as a 6-byte offset. In testing an altar animation went from 5.1 MB to 0.46 MB per ten seconds and the client showed the same particles, placed to within a millimetre. Other players are sent the ordinary packets. Setting: `mergeParticleRuns`. |
| **Small-packet container** (needs PulseNet on the client) | The connection only compresses packets over 256 bytes, so entity moves and display updates, which are a few dozen bytes each, go uncompressed. To a client with PulseNet, the small packets of each flush go inside one larger packet that is compressed as a whole, and the client takes it apart again before decoding. In testing a field of animated display entities went from 877 KB to 106 KB per ten seconds, and moving mobs from 270 KB to 181 KB. It works with Krypton, and is not used on a connection where another mod has its own handlers in the pipeline. Setting: `smallPacketContainer`. |
| **Mob velocity thinning** | Mobs standing close together push each other every tick, and for each push vanilla sends a velocity packet for the mob to everyone watching: a packed pen of 80 animals is 1,600 velocity packets a second per viewer. The client does not move a mob by its velocity (position packets do that), and for most mobs it shows in nothing but the drift of a splash. With this on, such a mob's velocity is sent at once for a jump, a fall or a stop, and otherwise no more often than every `mobVelocityInterval` ticks. In testing the pen sent 90% fewer velocity packets and 45% fewer packets in all, a vanilla client received 41% fewer bytes, and mobs were no further from the server's positions than before. Mobs whose looks depend on velocity (bees, dolphins, squid, wolves, iron golems, breezes, guardians, nautiluses, the dragon and the wither), players, ridden or gliding mobs, the knockback from a hit and everything that is not a mob are sent as vanilla sends them. Mobs from other mods are left alone unless `thinMobVelocityAlso` names them. It needs nothing on the client and works beside VMP. Not part of `minimalImpact`. Setting: `thinMobVelocity`. |
| **A network thread per player** | A network thread does one thing at a time. Vanilla makes two per processor and deals players out in turn, so on a small host several players share one, and while one of them loads chunks (most of a millisecond of compression each, up to seventy a tick) the others on that thread wait. With this on, a dedicated server makes a thread for every player slot (up to 64) and puts each new player on the thread with the fewest. A thread with nobody on it is never started. Measured on two cores with 21 players, Linux: the bystanders' flushes held up 25 ms or more by one loading player went from 30 to 139 a run to none, with tick time and chunk rate unchanged. On Windows, where waking a thread costs more, it took 0.4 ms a tick more server-thread time. A host with more processors than half its players has nothing to gain and is left as it is. Read when the server starts. Settings: `networkThreadPerPlayer`, `networkThreads`. |
| **Pushed-mob pacing** | The other half of a packed pen's traffic. A shove from another mob makes vanilla send the shoved mob's position at once, so every mob in the pen is sent every tick, where a mob that walks by itself is sent every third. With this on, a shove between two mobs does not ask for that: the mob moves on the server as before, its position goes out at its ordinary pace, and the client eases it there as it does for any walking mob. In testing the pen sent 66% fewer move packets on top of velocity thinning; the two together took a vanilla client's traffic from about 40 KB a second to 9.5. A shove a player takes part in, and the mobs velocity thinning leaves alone, are sent as vanilla sends them. Not part of `minimalImpact`. Setting: `pacePushedMobs`. |
| **Feature switches** | Every optimisation has its own setting (`auto`, `on` or `off`) and a list of mods that already do the same job. The presets above switch them in groups. On `auto` it turns itself off while one of those mods is installed. `/pulse features` shows what is running. |
| **Hot-Reloadable Config** | Settings live in `config/pulse.properties` and can be changed in game (`/pulse config`, `/pulse reload`) with no restart. |

---

## Commands

| Command                           | Description                                              |
|:----------------------------------|:---------------------------------------------------------|
| `/pulse`                          | Displays the current PulseNet version.                   |
| `/pulse reload`                   | Reloads the configuration from disk.                     |
| `/pulse config`                   | View and modify all configuration settings in-game.      |
| `/pulse features`                 | Lists each feature, whether it is running and why not, and which preset it belongs to. |
| `/pulse preset`                   | Lists the presets and says which one the features are set as. |
| `/pulse preset <allDisabled\|minimalImpact\|maxPerformance>` | Loads a preset: switches every feature the way it has them and saves the file. |
| `/pulse bench <scenario> [amount] crowd` | The same, with every other player online brought to stand around you for the run and put back afterwards. |
| `/pulse bench <scenario> [amount]` | Runs a bench scenario around you (or the first player online, from the console) and writes its CSVs. Scenarios: `idle`, `particles`, `particlesearly`, `particleslate`, `holders`, `entities`, `herd`, `pen`, `interact`, `chunks`, `chunkholders`, and `particlestress` (what BorisLib's `testmod particlestress` sends, with `stressplain` and `stressbundled` as the same load sent packet by packet and in bundles). The amount is ticks, or teleports for the two chunk scenarios. |
| `/pulse bench stop`               | Ends the running scenario without writing results.       |
| `/pulse probe`                    | Shows measured traffic for the whole server.             |
| `/pulse probe top [bytes\|count]` | Shows the busiest packet types.                          |
| `/pulse probe sizing`             | Shows the counters that size planned optimisations, what the particle gate kept back, and how long each flush hold lasted: unbatched sends, small packets, bundles, traffic inside chunk batches, repeated entity updates, backlog and particle runs. |
| `/pulse probe sources`            | Shows which mods the packets came from, with packets a second and an estimated size for each. Needs `/pulse config probeSources true`. |
| `/pulse probe sources <mod>`      | Shows one mod's packets by which of its classes they came through. |
| `/pulse probe player <player>`    | Shows measured traffic for one player, and their client's numbers if it has PulseNet. |
| `/pulse probe reset`              | Starts a new measurement window, on the server and on clients with PulseNet. |
| `/pulse probe dump [label]`       | Writes the window to a CSV in `pulsenet-probe/`, plus one CSV per client with PulseNet. |

Client commands, available on any server when the client has PulseNet:

| Command                             | Description                                           |
|:------------------------------------|:------------------------------------------------------|
| `/pulseclient probe`                | Shows what this client has measured.                  |
| `/pulseclient probe reset`          | Starts a new measurement window on this client.       |
| `/pulseclient probe dump [label]`   | Writes this client's window to a CSV in its own `pulsenet-probe/` folder. |
| `/pulseclient bench allow`          | Lets bench runs on this server make this client hit, break blocks and click in its inventory, which the `interact` scenario needs. Off by default, and off again on every new connection. |
| `/pulseclient bench deny`           | Takes that permission back.                           |

### Config Commands
These adjust settings in `pulse.properties` without a restart. Add a value to set the setting, or leave it off to view the current one. `/pulse config reset <setting>` and `/pulse config resetAll` restore defaults.
* `/pulse config backlogShedKilobytes` How much a player's connection may have waiting to be sent, in kilobytes, before `shedParticlesWhenBackedUp` counts it as backed up. (default: 256)
* `/pulse config holdAfterTickFlushes` Packets sent after the tick has been flushed leave in one flush when the tick is over instead of one each. `auto` turns it off while `lazyPacketSubmission` is off; `off` is vanilla. (default: auto)
* `/pulse config holdBeforeTickFlushes` Packets sent after client packets have been handled and before the tick begins leave in one flush just before the tick instead of one each. `auto` turns it off while `lazyPacketSubmission` is off; `off` is vanilla. (default: auto)
* `/pulse config holdPacketPhaseFlushes` Replies sent while client packets are handled leave in one flush when that phase ends instead of one each. `auto` turns it off while `lazyPacketSubmission` is off; `off` is vanilla. (default: auto)
* `/pulse config lazyPacketSubmission` A packet that is not to be flushed yet is queued for the network thread without waking it. `auto` turns it off while VMP is installed, which does the same; `off` is vanilla. (default: auto)
* `/pulse config mergeParticleRuns` To a player whose client has PulseNet, particle packets that differ only in position go as one packet. `off` sends ordinary packets to everyone. (default: auto)
* `/pulse config mobVelocityInterval` The fewest ticks between two velocity packets for a thinned mob, not counting jumps, falls and stops. (default: 10)
* `/pulse config mobVelocityThreshold` How far a thinned mob's velocity has to be from the last one sent before it counts as changed, in thousandths of a block a tick. (default: 50)
* `/pulse config networkThreadPerPlayer` A dedicated server makes a network thread for every player slot and puts each new player on the one with the fewest. Read when the server starts. `auto` also leaves the number alone if you have set Netty's `io.netty.eventLoopThreads` yourself; `off` is vanilla. (default: auto)
* `/pulse config networkThreads` How many network threads `networkThreadPerPlayer` makes. 0 works it out: one for every player slot and two over, no fewer than vanilla's and no more than 64. Read when the server starts. (default: 0)
* `/pulse config pacePushedMobs` A mob shoved by another mob keeps its ordinary pace of position updates and is not sent every tick. Not part of `minimalImpact`. (default: auto)
* `/pulse config particleSettingFilter` A player on the Decreased or Minimal particle setting is not sent the particles their client would discard. `off` is vanilla. (default: auto)
* `/pulse config probeEnabled` When true, each player's connection is measured from the moment it connects. Changing this affects connections made afterwards. (default: true)
* `/pulse config probeSourceSamples` The most call stacks `probeSources` reads in a second. (default: 100)
* `/pulse config probeSources` When true, a sample of the packets sent has its call stack read, so that `/pulse probe sources` can say which mod each came from. (default: false)

* `/pulse config shedParticlesWhenBackedUp` A player whose connection has been backed up for a quarter of a second is sent no particles until it has caught up. Not part of `minimalImpact`. (default: auto)

* `/pulse config thinMobVelocity` Most mobs' velocity is sent at once for a jump, a fall or a stop, and otherwise no more often than every `mobVelocityInterval` ticks. Not part of `minimalImpact`. (default: auto)
* `/pulse config thinMobVelocityAlso` Entity types added by mods that `thinMobVelocity` treats like vanilla's ordinary mobs, by id and separated by commas. Only list a mob whose client side does nothing with its velocity. (default: none)

* `/pulse config smallPacketContainer` To a player whose client has PulseNet, the small packets of each flush go inside one larger packet so that they are compressed. `off` sends every packet by itself. (default: auto)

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
| `pulsenet.preset` | `GAMEMASTERS` | List the presets and load one |
| `pulsenet.probe` | `GAMEMASTERS` | View, reset and export measured traffic |
| `pulsenet.bench` | `GAMEMASTERS` | Run and stop bench scenarios |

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