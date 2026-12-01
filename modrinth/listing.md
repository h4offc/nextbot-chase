# Modrinth listing: Nextbot Chase

Everything to fill in on Modrinth, in the order the project pages ask for it.

## Icon

`icon.png` (512×512): "nextbot" over "CHASE" in pixel art. The mod's own icon (shown in Mod Menu) is the same
picture at 128×128 in `src/main/resources/assets/nextbotchase/icon.png`.

## Summary (max 256 characters)

```
Adds a Nextbot game mode: outlast the nextbots or find the keys and escape while flat pictures chase you down. Garry's Mod-style bunny hopping and ragdoll deaths, your own PNG/GIF nextbots and sounds, and multiplayer support.
```

## Description

Paste `description.md`. Its links already point to the GitHub repo (https://github.com/h4offc/nextbot-chase),
and the GIF at the top is loaded from the repo, so it shows up once the repo is public.

## Gallery

Upload the files from `gallery/` with these titles and descriptions. Mark `01-run.png` as **featured**
(it becomes the project's banner image).

| File | Title | Description |
|---|---|---|
| `01-run.png` | Run! | A round starts in a backrooms-style hall, and nextbot is already right behind you. |
| `02-look-back.png` | Don't look back | The screen edges turn red and shake as a nextbot closes in. |
| `03-caught.png` | Caught | Get touched by a nextbot and your body is flung away as a ragdoll. The camera stays on it until the round ends. |
| `04-nextbots-outdoors.png` | Make your own nextbots | Any PNG or animated GIF can be a nextbot. These three were added through the in-game menu. |
| `05-megastructure.png` | The Megastructure | An endless concrete complex of giant halls and pits with catwalks. Something is waiting on the other side. |
| `06-escape-keys.png` | Find the keys | In Escape, glowing keys are hidden around you, and the HUD points to the nearest one. |
| `07-escape-exit.png` | Get out | Once every key is found, an exit opens far away. Reach it before the nextbots reach you. |

## Project settings

- **Categories:** Adventure, Game Mechanics, Minigame
- **Environment:** Client and server: **required on both**
- **License:** MIT
- **Links:** Source code: https://github.com/h4offc/nextbot-chase · Issues: https://github.com/h4offc/nextbot-chase/issues

## Version 0.1.0-beta.1

- **File:** `build/libs/nextbotchase-0.1.0-beta.1.jar` (don't upload the `-sources` jar as the main file)
- **Version number:** `0.1.0-beta.1`
- **Release channel:** Beta
- **Loader:** Fabric · **Game version:** 1.21.11
- **Dependencies:** Fabric API (required), Mod Menu (optional)
- **Changelog:** paste the 0.1.0-beta.1 section of `CHANGELOG.md`

## Re-recording the screenshots

`gradlew runClientGameTest -Pshowcase` replays the whole showcase and writes the screenshots and GIF frames to
`build/run/clientGameTest/showcase/`. The three showcase nextbots live in `src/gametest/resources/showcase/`. They are
only used for the recording and are not part of the mod.
