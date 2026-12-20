<div align="center">

<img src="src/main/resources/assets/pulsenet/icon.png" alt="PulseNet" width="160">

# PulseNet

**Network performance for Fabric servers: fewer wake-ups, fewer socket writes and fewer packets.<br/>All Server-Sided; Players don't need any mods, and players who add it are sent even less.**

[![Modrinth Downloads](https://img.shields.io/modrinth/dt/C5TrjUEt?style=for-the-badge&logo=modrinth&logoColor=white&label=Modrinth&color=00AF5C)](https://modrinth.com/mod/pulsenet)
[![CurseForge Downloads](https://img.shields.io/curseforge/dt/1578175?style=for-the-badge&logo=curseforge&logoColor=white&label=CurseForge&color=F16436)](https://www.curseforge.com/minecraft/mc-mods/pulsenet)
[![Minecraft Version](https://img.shields.io/modrinth/game-versions/C5TrjUEt?style=for-the-badge&label=Minecraft&color=E83A5C)](https://modrinth.com/mod/pulsenet/versions)
[![Latest Release](https://img.shields.io/github/v/release/Pulse-MC/PulseNet?style=for-the-badge&label=Release&color=E83A5C)](https://github.com/Pulse-MC/PulseNet/releases/latest)

[![Discord](https://img.shields.io/discord/1403978074550439966?style=for-the-badge&logo=discord&logoColor=white&label=Discord&color=5865F2)](https://discord.gg/dTKPeNEg6r)
[![Donate](https://img.shields.io/badge/Support-Donate-EA4AAA?style=for-the-badge)](https://borisshoes.net/donate)
[![Requires Fabric API](https://img.shields.io/badge/Requires-Fabric_API-DBD0B4?style=for-the-badge)](https://modrinth.com/mod/fabric-api)
[![Server-side](https://img.shields.io/badge/Environment-Server--side-C65135?style=for-the-badge)](#installation)
[![Client optional](https://img.shields.io/badge/Client-Optional-2D7FF9?style=for-the-badge)](#on-the-client-optional)

</div>

PulseNet is a network performance mod for Fabric servers, built for servers with ten or more players and for servers that run mods which send a lot of particles and display entities. It cuts what sending a packet costs the server thread, stops sending what a player's client would throw away, and quiets the traffic of crowded mobs. It never rewrites a packet and never changes the order packets arrive in, every optimization has its own switch, and every one of them was measured before it was kept. It only needs to be installed on the server.

## Contents
- [Features](#features)
- [Getting Started](#getting-started)
- [Installation](#installation)
- [Need a Server?](#need-a-server)
- [Presets](#presets)
- [Optimizations](#optimizations)
  - [Sending](#sending)
  - [Particles](#particles)
  - [Mobs](#mobs)
  - [With PulseNet on the Client](#with-pulsenet-on-the-client)
- [Compatibility](#compatibility)
- [Settings Menu](#settings-menu)
- [Measuring Your Server](#measuring-your-server)
- [Commands](#commands)
- [Configuration](#configuration)
- [Permission Nodes](#permission-nodes)
- [Building from Source](#building-from-source)
- [Support and Contributing](#support-and-contributing)
- [Support My Work](#support-my-work)
- [Try My Other Mods!](#try-my-other-mods)
- [Credits](#credits)
- [License](#license)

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

## Getting Started
1. **Install it and start the server.** There is nothing to set up. A new install runs every optimization.
2. **See what is running.** `/pulse gui` opens the settings menu, and `/pulse features` lists the same in chat.
3. **Pick a preset if you want vanilla behavior to the letter.** `/pulse preset minimalImpact` keeps only the optimizations no player can notice. The [Presets](#presets) section lists what the other three could change.
4. **Look at your traffic.** `/pulse probe` shows what the server has sent, and `/pulse probe top` shows the busiest packet types.
5. **Find the mod behind it.** Turn on `/pulse config probeSources true`, wait a minute, and run `/pulse probe sources`.

## Installation
1. Install [Fabric Loader](https://fabricmc.net/use/server/) 0.20.1 or newer and [Fabric API](https://modrinth.com/mod/fabric-api) on your server.
2. Download PulseNet from [Modrinth](https://modrinth.com/mod/pulsenet), [CurseForge](https://www.curseforge.com/minecraft/mc-mods/pulsenet) or [GitHub Releases](https://github.com/Pulse-MC/PulseNet/releases) and put the jar in the server's `mods` folder. Every other library the mod uses, including [BorisLib](https://github.com/borisshoes/BorisLib), is bundled in the jar.

PulseNet needs Minecraft 26.4 and Java 25. Players do not need to install anything.

### On the Client (Optional)
A player can put the same jar in their own `mods` folder, with Fabric API. On a server that runs PulseNet, that player is then sent particle runs and the small-packet container (see [With PulseNet on the Client](#with-pulsenet-on-the-client)). On any server, the client gets `/pulseclient probe`, which measures frame times and what the client receives. A client with PulseNet can still join servers without it.

### Updating from 1.x
PulseNet 2.0 is a rewrite. The packet batching of 1.x is gone, because the vanilla server has batched packets per tick by itself since Minecraft 1.20.2. Settings from older versions are left in `config/pulse.properties` under "Unrecognized settings" and are not used.

## Need a Server?
[![RealisticNode Server Hosting](https://raw.githubusercontent.com/borisshoes/ArcanaNovum/main/non-mod-resources/realistic_node.png)](https://realisticnode.com/boris)

I've partnered with **[RealisticNode](https://realisticnode.com/boris)** for Minecraft server hosting. As someone with 15 years of Server Hosting experience, I can say they do everything right: You know exactly what hardware you are paying for, their dashboard is modern and their prices are fair. I put their Ryzen 9 9950X plan through hell with a group of friends and it held up. Use code **`BORIS`** at checkout for **10% off**.

*Disclaimer: I do earn a commission anytime someone uses my link and code, so if you are looking to host a server for you and your friends and you want to support my work, this is one way to do so.*

## Presets
Every optimization is in one of two groups, and three presets switch them together. `/pulse preset <name>` loads one and saves it, and `/pulse preset` shows which one you are on.

| Preset | What runs |
|---|---|
| `allDisabled` | Nothing. The server sends what vanilla sends, when vanilla sends it. Use it to rule PulseNet out when something looks wrong. |
| `minimalImpact` | Only what a player cannot tell from vanilla. For servers that want vanilla behavior to the letter. |
| `maxPerformance` | Everything, including three optimizations a player might notice in some situation. **A new install starts here.** |

| Optimization | Preset | What a player could notice |
|---|---|---|
| Lazy packet submission | `minimalImpact` | Nothing. The same packets in the same order, flushed at the same points. Only how the network thread is woken changes. |
| One flush for the client-packet phase, before-tick sends and after-tick sends | `minimalImpact` | Nothing. The same packets in the same order, leaving together at the end of a stretch that lasts a millisecond at most. |
| Particle setting filter | `minimalImpact` | Nothing. A player on Decreased or Minimal is sent the share of particles their client would have kept, chosen with the client's own odds. |
| A network thread per player | `minimalImpact` | Nothing. No packet is changed. |
| Particle runs | `minimalImpact` | Nothing. Positions travel in steps of about a millimeter (1/1024 block). Only for clients with PulseNet. |
| Small-packet container | `minimalImpact` | Nothing. The client unpacks exactly the packets that went in. Only for clients with PulseNet. |
| Particle shedding for slow links | `maxPerformance` | A player whose connection is backed up sees no particles until it has caught up. |
| Mob velocity thinning | `maxPerformance` | The drift of the splash when an ordinary mob lands in water can be up to half a second out of date. |
| Pushed-mob pacing | `maxPerformance` | Mobs jostling in a packed pen are drawn a little later: 0.13 blocks from where the server has them on average, against 0.10 in vanilla. |

A preset sets the optimizations and nothing else. The probe and the numbers that tune an optimization stay as they are. An optimization that a preset turns on is put on `auto`, so it still steps aside for a mod that does the same job. You can switch any one of them by itself afterwards with `/pulse config` or in the settings menu.

## Optimizations
Each optimization is named with its setting in `config/pulse.properties`. The numbers come from the mod's own bench scenarios, run with the optimization off and on by turns on Minecraft 26.4.

### Sending
**Lazy packet submission** (`lazyPacketSubmission`). Vanilla hands every packet to a network thread as a task of its own, and each hand-over wakes that thread if it is asleep. With one player it rarely is. With many players spread over several network threads it nearly always is, and waking them becomes most of what the server thread does. PulseNet queues a packet that is not to be flushed yet without the wake-up, and the flush that follows wakes the thread once. VMP does the same, so PulseNet leaves this to VMP when both are installed.

**One flush for after-tick sends** (`holdAfterTickFlushes`). Vanilla holds flushes back while the world ticks, then goes back to one socket write per packet. Fabric's end-of-tick event comes after that, so everything a mod sends from it, such as a particle animation on a timer, is written packet by packet. PulseNet keeps holding until the tick is over and flushes once. With one player, 81,600 particle packets went from 81,730 socket writes to 306, and the network thread's sending work fell by two thirds.

**One flush for before-tick sends** (`holdBeforeTickFlushes`). The same for Fabric's start-of-tick event, which fires just before vanilla's own hold begins.

**One flush for the client-packet phase** (`holdPacketPhaseFlushes`). Replies sent while the server handles client packets are also written one by one in vanilla. A player's chunk view moves in that phase, so a teleport is several hundred single writes, and so is a row of chunks every time someone crosses a chunk border. PulseNet flushes once when the phase ends, or after 1 ms if the phase is long. A teleport's 473 writes become one.

The three flush holds need lazy packet submission, PulseNet's or VMP's, and turn themselves off without it.

**A network thread per player** (`networkThreadPerPlayer`, `networkThreads`). A network thread does one thing at a time. Vanilla makes two per processor and deals players out in turn, so on a small host several players share one, and while one of them loads chunks the others on that thread wait. With this on, a dedicated server makes a thread for every player slot (up to 64) and puts each new player on the thread with the fewest players. A thread with nobody on it is never started. On two cores with 21 players on Linux, the other players' flushes held up 25 ms or more by one loading player went from between 30 and 139 a run to none, with tick time and chunk rate unchanged. On Windows, where waking a thread costs more, it took 0.4 ms a tick more server-thread time. A host with more processors than half its player slots has nothing to gain and is left as it is. This is read when the server starts.

### Particles
**Particle setting filter** (`particleSettingFilter`). A client on the Decreased particle setting throws away a third of the particles it is sent, and one on Minimal nearly all of them. Vanilla sends them anyway. PulseNet makes the same draw on the server and sends only what the client would have shown, marked so the client does not thin it again. A Decreased player was sent a third less and saw the same number of particles, and a Minimal player was sent none.

**Particle shedding for slow links** (`shedParticlesWhenBackedUp`, `backlogShedKilobytes`). A particle-heavy scene can be half a megabyte a second to each viewer. On a link that cannot carry it, everything else the player is sent queues up behind the particles until they time out. When a player's connection has been backed up for a quarter of a second, PulseNet stops sending that player particles until it has caught up. A slow connection's queue stayed near 0.5 MB where vanilla's reached 21.5 MB in twenty seconds. Not part of `minimalImpact`.

### Mobs
**Mob velocity thinning** (`thinMobVelocity`). Mobs standing close together push each other every tick, and for each push vanilla sends a velocity packet for the mob to everyone watching. A packed pen of 80 animals is 1,600 velocity packets a second per viewer. The client does not move a mob by its velocity, since position packets do that, and for most mobs the velocity shows in nothing but the drift of a splash. With this on, such a mob's velocity is sent at once for a jump, a fall or a stop, and otherwise no more often than every `mobVelocityInterval` ticks. The pen sent 90% fewer velocity packets and 45% fewer packets in all, and a vanilla client received 41% fewer bytes. Not part of `minimalImpact`.

These are always sent as vanilla sends them: mobs whose looks depend on velocity (bees, dolphins, squid, wolves, iron golems, breezes, guardians, nautiluses, the Ender Dragon and the Wither), players, ridden or gliding mobs, the knockback from a hit and everything that is not a mob. Mobs from other mods are left alone unless `thinMobVelocityAlso` names them.

**Pushed-mob pacing** (`pacePushedMobs`). The other half of a packed pen's traffic. A shove from another mob makes vanilla send the shoved mob's position at once, so every mob in the pen is sent every tick, where a mob that walks by itself is sent every third. With this on, a shove between two mobs does not ask for that. The mob moves on the server as before, its position goes out at its ordinary pace, and the client eases it there as it does for any walking mob. The pen sent 66% fewer move packets on top of velocity thinning, and the two together took a vanilla client's traffic from about 40 KB a second to 9.5. A shove a player takes part in, and the mobs that velocity thinning leaves alone, are sent as vanilla sends them. Not part of `minimalImpact`.

### With PulseNet on the Client
These two apply only to players who have the mod installed. Everyone else is sent ordinary packets.

**Particle runs** (`mergeParticleRuns`). An effect drawn one particle packet per point repeats the same 36 bytes of particle type, color and settings for every point. To a client with PulseNet, a run of such packets goes as one, with each further point as a 6-byte offset. An altar animation went from 5.1 MB to 0.46 MB per ten seconds, and the client showed the same particles, placed to within a millimeter.

**Small-packet container** (`smallPacketContainer`). The connection only compresses packets over 256 bytes, so entity moves and display updates, which are a few dozen bytes each, go uncompressed. To a client with PulseNet, the small packets of each flush go inside one larger packet that is compressed as a whole, and the client takes it apart again before decoding. A field of animated display entities went from 877 KB to 106 KB per ten seconds, and moving mobs from 270 KB to 181 KB. It is not used on a connection where another mod has its own handlers in that part of the pipeline.

## Compatibility
PulseNet wraps the vanilla calls it changes and always passes on to the original, so other mods' hooks on the same code still run. An optimization on `auto` turns itself off while a mod that does the same job is installed, and `/pulse features` says when that has happened.

| Mod | Status |
|---|---|
| [Krypton](https://modrinth.com/mod/krypton) | Tested together. Krypton replaces the compression step and the small-packet container keeps working with it. |
| [VMP](https://modrinth.com/mod/vmp-fabric) | Tested together. VMP has its own lazy packet submission, so PulseNet's steps aside and the flush holds use VMP's. |
| [Lithium](https://modrinth.com/mod/lithium) | Tested together. The mob optimizations gave the same results with and without it. |
| [Polymer](https://modrinth.com/mod/polymer) | Every packet PulseNet sends goes through the same path as vanilla's, so Polymer's packet rewriting still applies. |
| [Carpet](https://modrinth.com/mod/carpet) | Not tested in game yet. Its code does not touch the same places, and fake players, which have no real connection, are left alone. |

A client without PulseNet is spoken to in the vanilla protocol, so vanilla clients need nothing.

## Settings Menu
`/pulse gui` opens a chest menu with everything in one place:

- **Presets.** The three presets, with the current one highlighted. Click one to load it.
- **Optimizations.** One button each, green when running, gray when off and orange when it has stepped aside for another mod. The tooltip explains what it does, which preset it belongs to and why it is not running. Click to turn it on or off. For an optimization that gives way to another mod, right click forces it on anyway.
- **Other settings.** Switches toggle on a click. Numbers and lists open a text field. Right click resets a setting to its default.
- **Reload.** Reads `config/pulse.properties` again.

Every change takes effect at once and is saved. The menu checks the same permission nodes as the commands, so a player who may open it but not change a setting can only look. The icons come from BorisLib's resource pack if your server hosts it, and show as vanilla items otherwise.

## Measuring Your Server
PulseNet counts what each player's connection really sends: packets and bytes per packet type at the encoder, frames, bytes and flushes on the wire, tasks handed to the network threads, how long packets wait to be flushed, and how fast chunks load against the rate the client asks for.

- **Probe.** `/pulse probe` shows the whole server, `/pulse probe player <player>` shows one player, and `/pulse probe top` shows the busiest packet types. `/pulse probe reset` starts a new window and `/pulse probe dump` writes it to a CSV in `pulsenet-probe/`.
- **Traffic by mod.** A server-side mod sends vanilla packet types, so counting by type cannot say which mod to look at. With `probeSources` on, a sample of the sends has its call stack read, and `/pulse probe sources` lists who asked for the packets. `arcananovum > borislib > minecraft:ServerLevel` is Arcana Novum calling BorisLib calling vanilla's `sendParticles`, and `minecraft:ServerEntity` is vanilla's own entity tracking. `/pulse probe sources <mod>` breaks one mod's sends down by class. Sizes are estimates from each packet type's average, within 2% of the real total in testing. It reads at most `probeSourceSamples` stacks a second however busy the server is, and costs nothing while off. A mod that queues packets for another mod to send later shows up as that other mod.
- **Client probe.** On a client with PulseNet: frame times, how long each frame spends handling packets, what the network thread receives, how many particles are alive and every chunk batch the client times. On a server with PulseNet, the server's reset and dump commands collect it too, so one command gives both ends of the same window.
- **Bench scenarios.** The numbers in this README come from repeatable load scenarios that ship with the mod as development tools. See [Bench](#bench).

## Commands
### General
* ```/pulse``` Shows the installed PulseNet version.
* ```/pulse gui``` Opens the settings menu.
* ```/pulse reload``` Reloads `config/pulse.properties`.
* ```/pulse features``` Lists each optimization, whether it is running, why not if it is not, and which preset it belongs to.
* ```/pulse preset``` Lists the presets and says which one the optimizations are set as.
* ```/pulse preset <allDisabled|minimalImpact|maxPerformance>``` Loads a preset and saves the file.
* ```/pulse config``` Lists all settings. See [Configuration](#configuration).

### Probe
* ```/pulse probe``` Shows measured traffic for the whole server.
* ```/pulse probe top [bytes|count]``` Shows the busiest packet types, by bytes or by number of packets.
* ```/pulse probe player <player>``` Shows measured traffic for one player, and their client's numbers if it has PulseNet.
* ```/pulse probe sizing``` Shows the counters behind each optimization: what the particle gate kept back, how long each flush hold lasted, unbatched sends, small packets, bundles, repeated entity updates and backlog.
* ```/pulse probe sources``` Shows which mods the packets came from, with packets a second and an estimated size for each. Needs `probeSources` to be true.
* ```/pulse probe sources <mod>``` Shows one mod's packets by which of its classes they came through.
* ```/pulse probe reset``` Starts a new measurement window, on the server and on clients with PulseNet.
* ```/pulse probe dump [<label>]``` Writes the window to a CSV in `pulsenet-probe/`, plus one CSV per client with PulseNet.

### Bench
These are development tools. They exist when the game is run from Gradle, and in a released jar only when it is started with `-Dpulsenet.dev=true`.
* ```/pulse bench <scenario> [<amount>]``` Runs a bench scenario around you, or around the first player online when run from the console, and writes its CSVs. The amount is in ticks, or in teleports for the two chunk scenarios.
* ```/pulse bench <scenario> [<amount>] crowd``` The same, with every other player online brought to stand around you for the run and put back afterwards.
* ```/pulse bench stop``` Ends the running scenario without writing results.
* ```/pulseclient bench allow``` On a client with PulseNet: lets bench runs on this server make this client hit, break blocks and click in its inventory, which the `interact` scenario needs. Off by default, and off again on every new connection.
* ```/pulseclient bench deny``` Takes that permission back.

Each run sets its scene up at a test site, measures a fixed window on the server and on clients with PulseNet, writes the CSVs and puts everything back.

| Scenario | What it plays |
|---|---|
| `idle` | A player standing still. |
| `particles`, `particlesearly`, `particleslate` | An altar's worth of particles, sent during the tick, before it or after it. |
| `particlestress`, `stressplain`, `stressbundled` | What BorisLib's `testmod particlestress` sends, and the same load sent packet by packet or in bundles. |
| `holders`, `entities` | A field of animated Polymer display entities, and mobs walked in circles. |
| `herd`, `pen` | Mobs left to wander a roomy pen, or packed into a small one. |
| `interact` | A player hitting, breaking blocks and clicking in their inventory. Needs a client with PulseNet that has run `/pulseclient bench allow`. |
| `chunks`, `chunkholders` | Teleports that reload the whole view, without and with display entities in it. |

### Client
These exist on a client with PulseNet, on any server.
* ```/pulseclient probe``` Shows what this client has measured.
* ```/pulseclient probe reset``` Starts a new measurement window on this client.
* ```/pulseclient probe dump [<label>]``` Writes this client's window to a CSV in its own `pulsenet-probe/` folder.

## Configuration
Settings are stored in `config/pulse.properties`. They can also be viewed and changed in game, where changes take effect immediately and are saved, either in the [settings menu](#settings-menu) or with these commands:

* ```/pulse config``` Lists all settings.
* ```/pulse config <setting> [<value>]``` Shows a setting, or changes it if a value is given.
* ```/pulse config reset <setting>``` Resets a setting to its default.
* ```/pulse config resetAll``` Resets every setting to its default.

### Optimizations
Each of these is `auto`, `on` or `off`. `auto` runs the optimization unless a mod that does the same job is installed or something it needs is off. `on` runs it regardless, and `off` is vanilla.

| Setting | Default | Description |
|---|---|---|
| `lazyPacketSubmission` | `auto` | A packet that is not to be flushed yet is queued for the network thread without waking it. `auto` turns it off while VMP is installed. |
| `holdPacketPhaseFlushes` | `auto` | Replies sent while client packets are handled leave in one flush when that phase ends instead of one each. `auto` turns it off while lazy packet submission is off. |
| `holdBeforeTickFlushes` | `auto` | Packets sent between the client-packet phase and the tick leave in one flush just before the tick. `auto` turns it off while lazy packet submission is off. |
| `holdAfterTickFlushes` | `auto` | Packets sent after the tick has been flushed leave in one flush when the tick is over. `auto` turns it off while lazy packet submission is off. |
| `particleSettingFilter` | `auto` | A player on the Decreased or Minimal particle setting is not sent the particles their client would discard. |
| `shedParticlesWhenBackedUp` | `auto` | A player whose connection has been backed up for a quarter of a second is sent no particles until it has caught up. Not part of `minimalImpact`. |
| `mergeParticleRuns` | `auto` | To a player whose client has PulseNet, particle packets that differ only in position go as one packet. |
| `smallPacketContainer` | `auto` | To a player whose client has PulseNet, the small packets of each flush go inside one larger packet so that they are compressed. |
| `thinMobVelocity` | `auto` | Most mobs' velocity is sent at once for a jump, a fall or a stop, and otherwise no more often than every `mobVelocityInterval` ticks. Not part of `minimalImpact`. |
| `pacePushedMobs` | `auto` | A mob shoved by another mob keeps its ordinary pace of position updates and is not sent every tick. Not part of `minimalImpact`. |
| `networkThreadPerPlayer` | `auto` | A dedicated server makes a network thread for every player slot and puts each new player on the one with the fewest. `auto` also leaves the number alone if you have set Netty's `io.netty.eventLoopThreads` yourself. Read when the server starts. |

### Tuning
| Setting | Default | Description |
|---|---|---|
| `backlogShedKilobytes` | `256` | How much a player's connection may have waiting to be sent, in kilobytes, before `shedParticlesWhenBackedUp` counts it as backed up. 16 to 1048576. |
| `mobVelocityInterval` | `10` | The fewest ticks between two velocity packets for a thinned mob, not counting jumps, falls and stops. 1 to 200. |
| `mobVelocityThreshold` | `50` | How far a thinned mob's velocity has to be from the last one sent before it counts as changed, in thousandths of a block a tick. 1 to 1000. |
| `thinMobVelocityAlso` | none | Entity types added by mods that `thinMobVelocity` treats like vanilla's ordinary mobs, by id and separated by commas. Only list a mob whose client side does nothing with its velocity. |
| `networkThreads` | `0` | How many network threads `networkThreadPerPlayer` makes. 0 works it out: one for every player slot and two over, no fewer than vanilla's and no more than 64. Read when the server starts. |

### Probe
| Setting | Default | Description |
|---|---|---|
| `probeEnabled` | `true` | Whether each player's connection is measured from the moment it connects. Changing this affects connections made afterwards. |
| `probeSources` | `false` | Whether a sample of the packets sent has its call stack read, so that `/pulse probe sources` can say which mod each came from. |
| `probeSourceSamples` | `100` | The most call stacks `probeSources` reads in a second. Each takes about 14 microseconds. 1 to 100000. |

## Permission Nodes
PulseNet uses Fabric API's permission API for command permissions, so it works with permission mods like LuckPerms. Each node has a fallback vanilla permission level for servers without a permissions mod.

### Commands
| Node | Default | Description |
|------|---------|-------------|
| `pulsenet.pulse` | `ALL` | Access the `/pulse` base command (shows version) |
| `pulsenet.gui` | `GAMEMASTERS` | Open the settings menu via `/pulse gui` |
| `pulsenet.reload` | `GAMEMASTERS` | Reload the config file, by command or in the settings menu |
| `pulsenet.features` | `GAMEMASTERS` | List the optimizations and their state |
| `pulsenet.preset` | `GAMEMASTERS` | List the presets and load one, by command or in the settings menu |
| `pulsenet.probe` | `GAMEMASTERS` | View, reset and export measured traffic |
| `pulsenet.bench` | `GAMEMASTERS` | Run and stop bench scenarios (development tool, see [Bench](#bench)) |

### Config Commands
`<name>` is the setting's name in lower case. For example, the nodes for `thinMobVelocity` are `pulsenet.config.thinmobvelocity.get` and `pulsenet.config.thinmobvelocity.set`. The settings menu checks the `set` node before it changes a setting.

| Node | Default | Description |
|------|---------|-------------|
| `pulsenet.config` | `GAMEMASTERS` | List all config values |
| `pulsenet.config.<name>.get` | `GAMEMASTERS` | Read a specific config value |
| `pulsenet.config.<name>.set` | `GAMEMASTERS` | Change a specific config value, or reset it with `reset <name>` |
| `pulsenet.config.reset_all` | `GAMEMASTERS` | Reset every config value to its default via `resetAll` |

The `/pulseclient` commands run on the player's own client and have no permission nodes.

## Building from Source
Building requires JDK 25.

```bash
./gradlew build
```

The mod jar is written to `build/libs/`. The build also runs the unit tests. `./gradlew runClientGameTest` runs the end-to-end tests, which start a real client and a real dedicated server and open a game window.

## Support and Contributing
- Questions and discussion: [Discord](https://discord.gg/dTKPeNEg6r)
- Bug reports and suggestions: [GitHub Issues](https://github.com/Pulse-MC/PulseNet/issues)
- Pull requests are welcome. Each supported Minecraft version has its own branch, so please target the one you are working on.
- When reporting a performance problem, a CSV from `/pulse probe dump` and the output of `/pulse features` help a lot.

## Support My Work
PulseNet and all of my other mods are free and will stay that way. I make them in my spare time, so if they have been useful to you or your server and you would like to help keep development going, you can chip in at [borisshoes.net/donate](https://borisshoes.net/donate). Supporters get access to special skins in [Arcana Novum](https://modrinth.com/mod/arcana-novum), along with a special role and channel on the [Discord](https://discord.gg/dTKPeNEg6r). Every bit is always appreciated.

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

## Credits
PulseNet began as a Fabric port of Pulse, a Paper fork by the PulseMC team (Tizis and justc2t). BorisShoes now maintains the whole project.

## License
PulseNet is licensed under the [Open Software License 3.0](LICENSE).

By using this project in any form, you hereby give your "express assent" for the terms of the license of this project, and acknowledge that I, BorisShoes, have fulfilled my obligation under the license to "make a reasonable effort under the circumstances to obtain the express assent of recipients to the terms of this License."
