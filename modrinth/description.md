![A nextbot chasing a player down a yellow hall](https://raw.githubusercontent.com/h4offc/nextbot-chase/main/modrinth/chase.gif)

# Nextbot Chase

**A new game mode for Minecraft: run from nextbots.** Nextbots are flat pictures that slide after you, faster than
you can sprint, and catch you the moment they touch you. No weapons, no health bar. Just you, your legs, and
whatever is grinning behind you.

> **Beta:** this is the first public version. Please report bugs and ideas in the [issue tracker](https://github.com/h4offc/nextbot-chase/issues)!

## Features

- **A separate Nextbot game mode.** Pick it on the Create World screen next to Survival, Hardcore and Creative.
  None of the mod's gameplay ever touches your other worlds.
- **Survive rounds.** Get a head start, then outlast the nextbots until the timer runs out. More of them join over
  time. Get caught and you watch the rest of the round.
- **Escape rounds.** Find the glowing keys hidden around you while you're hunted (the HUD points to the nearest
  one). Once your team has them all, an exit opens far away: reach it to escape before the nextbots get you.
- **Three movement modes.** Garry's Mod bunny hopping and air strafing, an easy bhop, or plain Minecraft.
  A speedometer shows how fast you're going.
- **The Megastructure.** An endless, procedurally generated concrete complex: giant halls, pits with catwalks,
  pillar mazes and terraces under fluorescent light. Take everyone there with `/nextbot map megastructure`.
- **Your own nextbots.** Add any **PNG or animated GIF** as a nextbot (drag and drop it onto the menu) and give it its
  own **chase sound** and **caught sound** (.ogg). Change its name, speed and size, or switch it off.
- **Multiplayer ready.** Pictures and sounds are sent to players automatically when they join. Everyone on a server
  plays with the same settings, and operators can change them in game.
- **Garry's Mod-style deaths.** Get caught and your body is flung away as a ragdoll; the camera stays on it.
- **Atmosphere.** A nextbot's chase sound swells as it closes in, and the screen edges turn red and shake when
  it's near (can be switched off).
- **Nothing but running.** No health, hunger, fall damage, mobs, portals, pop-ups or day/night cycle in Nextbot
  worlds. Time stays at noon.

## How to play

**Singleplayer:** Create World → click **Game Mode** until it says **Nextbot** → Create. Then type
`/nextbot start` in chat (no cheats needed in your own world).

**Server:** install the mod on the server **and** on every player's client. Before the server creates its world, add
this to `server.properties`:

```
nextbot-mode=true
```

Then an operator runs `/nextbot start` (or `/nextbot start escape`).

Press **N** in a Nextbot world to open the settings and manage nextbots (or use the settings button in Mod Menu).

| Command | What it does |
|---|---|
| `/nextbot start [mode] [seconds] [maxBots]` | Start a round (`survive` or `escape`; defaults from the settings) |
| `/nextbot stop` | Stop the current round |
| `/nextbot reload` | Reload settings and nextbots from the config folder |
| `/nextbot spawn [nextbot]` | Spawn one nextbot near you to try it out |
| `/nextbot map megastructure` / `overworld` | Take everyone to the Megastructure or back |

## Custom nextbots

The mod comes with a single plain "test" nextbot and **no sounds**, so it's up to you to bring the scares.
The nextbots in the screenshots (Toothy, Watcher and Gloom) are custom pictures added through the menu.

Big pictures and long GIFs are scaled down automatically, and stereo sounds are turned into mono so they fade with
distance. On a server, put nextbots in the server's `config/nextbotchase/nextbots/` folder and run `/nextbot reload`.

## Coming later

- More modes: **Infection**, **Darkness** and **Hide and Seek**
- Procedurally generated chase maps
- Newer Minecraft versions

## Requirements

- Minecraft **1.21.11** with **Fabric Loader**
- **[Fabric API](https://modrinth.com/mod/fabric-api)**
- [Mod Menu](https://modrinth.com/mod/modmenu) (optional, adds a settings button)

Source code: [GitHub](https://github.com/h4offc/nextbot-chase) · License: MIT
