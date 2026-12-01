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

### Movement (Nextbot worlds only)

- Ground movement is snappy, like in Source games.
- **Bunny hop:** hold jump to hop again as you land. Ground friction doesn't slow you down, so you keep your speed.
- **Air strafing:** in the air, hold A or D and turn the mouse the same way to build up speed.
- Walk up 1-block ledges without jumping. If you hit a 1-block ledge in mid-air, you're lifted onto it and keep
  your speed. This only works up to 1 block above where you jumped from, so no wall climbing. The camera glides up
  smoothly instead of snapping.
- Your speed is shown above the hotbar.

### Getting caught

Like in Garry's Mod: when a nextbot touches you, your body is flung away as a ragdoll that tumbles, bounces off
blocks and lands. Everyone nearby sees it, and your camera follows your body for a few seconds before you start
spectating. Bodies stay where they fell until the round ends.

### Commands (operators, or the singleplayer world owner)

| Command | What it does |
|---|---|
| `/nextbot start [mode] [seconds] [maxBots]` | Start a round (defaults come from the settings) |
| `/nextbot stop` | Stop the current round |
| `/nextbot reload` | Reload settings and nextbots from the config folder |
| `/nextbot spawn [nextbot]` | Spawn one test nextbot near you |

### Modes

| Mode | Status |
|---|---|
| **Survive**: stay alive until the timer runs out; more nextbots join over time. A nextbot catches anyone it touches. Leaving during a round counts as caught; players who join mid-round watch until the next one. | ✅ playable |
| Infection: caught players become nextbots | planned |
| Escape: collect items or reach the exit | planned |
| Darkness: little light, track nextbots by sound | planned |
| Hide and Seek: one player is the nextbot | planned |

## Settings and custom nextbots

Press **N** in a Nextbot world (or use the settings button in Mod Menu) to:

- change nextbot speed, round length, head start, how many nextbots come and how often, and turn the proximity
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
- `gradlew runClientGameTest` runs the automated in-game test. It checks the Create World button, the menus,
  GIF nextbots, no mobs, movement speeds, nextbot speed, chasing into water, ragdolls and the death cam, and saves
  screenshots to `build/run/clientGameTest/screenshots/`.

## License

MIT, see [LICENSE](LICENSE).
