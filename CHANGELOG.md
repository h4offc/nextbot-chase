# Changelog

## 0.1.0-beta.2 (not released yet)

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
