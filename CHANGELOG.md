# Changelog

## 0.1.0-beta.2 (not released yet)

- **Garry's Mod-style deaths:** a caught player's body is flung away as a ragdoll (with their skin) that tumbles,
  bounces and lands. Everyone nearby sees it, and the caught player's camera follows it for a few seconds.
  Bodies stay until the round ends.
- The jumpscare and its setting are gone (the ragdoll replaces it).
- Nextbots that get stuck right next to you (behind a wall, above a pond) now come back beside you.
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
