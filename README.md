# Nextbot Chase

![A nextbot chasing a player down a yellow hall](modrinth/chase.gif)

A Fabric mod that adds a **Nextbot** game mode: run from nextbots (flat pictures that chase you).
No health, no hunger, no fall damage, no mobs, no pop-ups, no portals, and no breaking, placing or using things.
Time and weather stand still (noon, clear sky). You just run, with Garry's Mod–style movement: bunny hopping, air strafing,
and stepping up 1-block ledges without jumping, even mid-hop.

Currently targets **Minecraft 1.21.11** (Fabric). Ports to 26.x are planned.

## Playing

**Singleplayer:** Create World → **Game Mode** button → click until it says **Nextbot** → Create.
Then type `/nextbot start` in chat. Cheats don't need to be on: the world owner can always use `/nextbot`.

A world is a Nextbot world only if it was created as one. That can't be changed later, and none of the
mod's gameplay (nextbots, rules, `/nextbot`) exists in other worlds.

**Multiplayer server:** install the mod on the server and on every player's client. Put this in
`server.properties` **before the server creates its world** (just like `hardcore=true`):

```
nextbot-mode=true
```

Then an operator runs `/nextbot start`. Players don't need the server's custom nextbots: pictures and sounds
are sent to them when they join.

### The Megastructure

An endless, empty concrete complex: a grid of enormous halls up to 48 blocks tall, with massive pillars, pits with
catwalks, raised platforms and mezzanines, pillar mazes, stepped terraces and stacks of crates, some halls walled
off with doorways. Fluorescent ceiling panels, grey haze in the distance, drifting dust, no sky and no day or night.
Every world's megastructure is different.

It's a dimension of every Nextbot world: an operator (or the singleplayer world owner) runs
`/nextbot map megastructure` to take everyone there, and `/nextbot map overworld` to go back. The world spawn moves
along, so new players, respawns and the end of every round put everyone in the same place.

### One spawn for everyone

When a round ends, everyone who played or watched goes back to the world spawn, the same spot new players and
respawns use. Move it with `/setworldspawn` (or `/nextbot map`).

### Movement (Nextbot worlds only)

The server picks one of three movement modes in the settings (the same for everyone):

- **Bhop:** Garry's Mod movement with its real numbers. Hold jump to hop again the instant you land, without losing
  speed; in the air, hold A or D and turn the mouse the same way to build speed (air strafing).
- **Easy bhop:** hold jump and steer with the keys. Every hop adds a little speed, no strafing skill needed.
- **Minecraft:** plain Minecraft movement.

Except in Minecraft mode you walk up 1-block ledges without jumping; with bunny hopping that works in mid-air too
(up to 1 block above where you jumped from, so no wall climbing), and the camera glides up smoothly. Your speed is
shown above the hotbar.

### Getting caught

Like in Garry's Mod: when a nextbot touches you, your body is flung away as a ragdoll that tumbles, bounces off
blocks and lands. Everyone nearby sees it. Your camera stays on your body until the round ends; move the mouse to
look around it. Bodies stay where they fell until the round ends.

Nextbots always know where you are, and they find their own way to you: no teleporting. They keep going however
far away you are, jump obstacles up to about 2 blocks, and take a detour when they get stuck.

### Commands (operators, or the singleplayer world owner)

| Command | What it does |
|---|---|
| `/nextbot start [mode] [seconds] [maxBots]` | Start a round (defaults come from the settings) |
| `/nextbot stop` | Stop the current round |
| `/nextbot reload` | Reload settings and nextbots from the config folder |
| `/nextbot spawn [nextbot]` | Spawn one test nextbot near you |
| `/nextbot map megastructure` / `overworld` | Take everyone (and the world spawn) to the Megastructure or back |

### Modes

| Mode | Status |
|---|---|
| **Survive**: stay alive until the timer runs out; more nextbots join over time. A nextbot catches anyone it touches. Leaving during a round counts as caught; players who join mid-round watch until the next one. | ✅ playable |
| **Escape**: glowing keys are hidden around you (spread out, and only where you can walk to them and back); find them all as a team while being hunted. The HUD points to the nearest key. Then an exit opens far away (a green doorway under a pillar of light, the HUD points the way) and one more nextbot comes. Reach it to escape: whoever gets out wins. | ✅ playable |
| Infection: caught players become nextbots | planned |
| Darkness: little light, track nextbots by sound | planned |
| Hide and Seek: one player is the nextbot | planned |

## Settings and custom nextbots

Press **N** in a Nextbot world (or use the settings button in Mod Menu) to:

- pick the mode `/nextbot start` plays and how many keys Escape has, the movement mode, change nextbot speed, round length, head start, how many nextbots come and how
  often, and turn the proximity
  effects (red screen edges and camera shake when a nextbot is close) on or off;
- **manage nextbots:** add your own from a **.png or animated .gif** (use the *Add nextbot...* button, or drag
  files onto the window; big pictures and GIFs are scaled down automatically), rename them, change their speed and size, give each its own **chase sound** and
  **caught sound** (.ogg; stereo files are turned into mono automatically so they fade with distance), or switch
  any of them off.

**Everyone on a server plays with the server's settings.** In a world, the menu shows the server's settings:
operators (or the owner of a singleplayer/LAN world) can change them for everyone, and other players see them
read-only. Outside a world, the menu edits your own settings, which your singleplayer and LAN worlds use.
On someone else's server, *Manage nextbots* shows the server's nextbots (read-only).

The mod comes with just one nextbot, a plain picture that says "test", and **no sounds at all**. A nextbot
without its own sounds is silent.

Everything is stored in `config/nextbotchase/`:

```
config/nextbotchase/settings.json
config/nextbotchase/nextbots/<name>/bot.json
config/nextbotchase/nextbots/<name>/image.png   (or image.gif)
config/nextbotchase/nextbots/<name>/chase.ogg   (optional)
config/nextbotchase/nextbots/<name>/caught.ogg  (optional)
```

On a server, edit the server's own `config/nextbotchase/` and run `/nextbot reload`.

## Building

Needs Java 21.

```
gradlew build
```

The mod jar ends up in `build/libs/nextbotchase-<version>.jar`.

- `gradlew runClient` starts Minecraft with the mod for testing.
- `gradlew runClientGameTest` runs the automated in-game tests. They check the Create World button, the menus,
  GIF nextbots, no mobs, movement speeds, nextbot speed, chasing into water, ragdolls and the death cam, the
  Megastructure, an Escape round, and a real dedicated server (joining, permissions, bunny hopping without
  rubber-banding, a round, `/nextbot map`, Escape). Screenshots go to `build/run/clientGameTest/screenshots/`.
- `gradlew runCircleBot` starts a second player called "Claude" that joins `localhost:25565` (servers with
  `online-mode=false`) and bunny hops in circles: handy for watching how nextbots chase someone.
- `gradlew installServer` copies the mod and Fabric API into a ready-to-run test server folder
  (`../NextbotChase-server` by default, or `-PserverMods=<server>/mods`).

## License

MIT, see [LICENSE](LICENSE).
