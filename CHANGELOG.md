# Changelog

## 0.1.0-beta.2

- **New mode: Escape.** Glowing keys are hidden around you; find them all together while the nextbots hunt you.
  Then an exit opens somewhere far away (a green glowing doorway under a pillar of light) and one more nextbot
  joins in. Reach the exit to escape. Whoever gets out wins; if nobody does before the time runs out, the
  nextbots win. The HUD points to the nearest key, and then to the exit (with how far, and how far up or down).
  Keys are spread out widely and only placed where you can walk to them and back; the exit only where you can
  walk to it.
  Start it with `/nextbot start escape`, or pick it as the default **Mode** in the settings, along with how many
  **keys** there are (1-20, default 6).
- `/nextbot start` without a mode now plays the mode picked in the settings.
- **Chase sounds get louder as a nextbot closes in** (much more steeply than before), so you can hear whether it's
  far away or right behind you. The sound still comes from the nextbot's direction.
- Nextbots in a round only appear where they can actually walk to you (no more getting stuck at the bottom of a
  pit).
- Fixed: a player made operator while online couldn't change the settings until they rejoined.
- Tested on a real dedicated server (joining, settings, permissions, bunny hopping without rubber-banding,
  rounds, ragdolls, `/nextbot map`, Escape).
- **The Megastructure:** a new dimension in every Nextbot world (`/nextbot map megastructure`, and
  `/nextbot map overworld` to go back). An endless, procedurally generated concrete complex of giant halls, pits
  with catwalks, platforms, pillar mazes, terraces and crates, with ceiling lights, haze and dust.
- **One spawn for everyone:** at the end of a round everyone goes back to the world spawn.
- **Movement modes** (a server setting): Bhop (Garry's Mod movement, reworked with its real numbers and finer air
  strafing), Easy bhop and Minecraft.
- **Garry's Mod-style deaths:** a caught player's body is flung away as a ragdoll (with their skin) that tumbles,
  bounces off walls and floors (with a thud) and lands. Everyone nearby sees it, and the caught player's camera
  stays on it until the round ends (move the mouse to look around). Bodies stay until the round ends.
- **Nextbots find their own way to you:** no teleporting. They keep moving however far away you are, plan long
  routes in stages, jump obstacles up to about 2 blocks and take detours when stuck.
- The jumpscare and its setting are gone (the ragdoll replaces it).
- Fixed: the speedometer showed too low a speed in Minecraft movement.
- Playtesting: `gradlew installPlaytest` puts the latest build into a Prism Launcher instance.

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
