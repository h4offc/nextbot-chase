# Changelog

## Unreleased

### Fixes
- The death camera no longer goes into walls, and no longer starts inside your own body for a moment.

## 0.1.0-beta.2

### New mode: Escape
- Glowing keys are hidden around you. Find them all together while the nextbots hunt you.
- Once every key is found, an exit opens somewhere far away: a green glowing doorway under a pillar of light. One
  more nextbot joins the hunt.
- Reach the exit to escape. Whoever gets out wins. If nobody gets out before time runs out, the nextbots win.
- The HUD points to the nearest key, then to the exit, and shows how far away it is and how far up or down.
- Keys are spread out widely and only placed where you can walk to them and back. The exit is only placed where you
  can walk to it.
- Start it with `/nextbot start escape`, or pick Escape as the default **Mode** in the settings. You can also set how
  many **keys** there are: 1 to 20, 6 by default.

### New
- **The Megastructure:** a new dimension in every Nextbot world. An endless, procedurally generated concrete complex
  of giant halls, pits with catwalks, platforms, pillar mazes, terraces and crates. Go there with
  `/nextbot map megastructure` and back with `/nextbot map overworld`.
- **Garry's Mod-style deaths:** a caught player's body is flung away as a ragdoll that tumbles, bounces and lands.
  The caught player's camera stays on it until the round ends; move the mouse to look around.
- **Movement modes:** Bhop, Easy bhop and plain Minecraft. It's a server setting, the same for everyone.
- **Chase sounds get louder as a nextbot closes in**, so you can tell whether it's far away or right behind you.
- **One spawn for everyone:** at the end of a round, everyone goes back to the world spawn.

### Changes
- `/nextbot start` without a mode now plays the mode picked in the settings.
- Bunny hopping was reworked with Garry's Mod's real numbers, and air strafing is finer.
- Nextbots plan longer routes, jump obstacles up to about 2 blocks and take detours when they get stuck.
- The jumpscare and its setting are removed. The ragdoll death replaces it.

### Fixes
- Nextbots no longer appear in places they can't walk to you from, like the bottom of a pit.
- A player made operator while online couldn't change the settings until they rejoined.

Everything was tested on a real dedicated server: joining, settings, permissions, bunny hopping without
rubber-banding, rounds, ragdolls, `/nextbot map` and Escape.

For developers: `gradlew installPlaytest`, `gradlew installServer` and `gradlew runCircleBot` help with playtesting.

## 0.1.0-beta.1

First public beta, for Minecraft 1.21.11 (Fabric).

- **Nextbot** game mode on the Create World screen (or `nextbot-mode=true` in `server.properties`).
- **Survive** mode: outlast the nextbots until the timer runs out.
- Garry's Mod–style movement: bunny hopping, air strafing, stepping up 1-block ledges (also mid-hop).
- Custom nextbots from PNG or animated GIF pictures, each with its own chase and caught sound (.ogg).
  Pictures and sounds are sent to players automatically.
- Server-wide settings: everyone on a server plays with the same settings; operators change them in game.
- Jumpscare, plus red screen edges and camera shake when a nextbot is close (both can be switched off).
- No health, hunger, fall damage, mobs, portals, pop-ups or day/night cycle in Nextbot worlds.
