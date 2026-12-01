# Modrinth listing: Nextbot Chase

Everything to fill in on Modrinth, in the order the project pages ask for it.

## Icon

`icon.png` (512×512): "nextbot" over "CHASE" in pixel art. The mod's own icon (shown in Mod Menu) is the same
picture at 128×128 in `src/main/resources/assets/nextbotchase/icon.png`.
Alternatives in `icon-alternatives/`: `icon_nb.png` (the "NB" ligature from your sketch, with "ext" and "ot") and
`icon_impact.png` (the same in the Impact typeface).
`make_icon.py` draws all of them: `python make_icon.py <output folder> impact words` for the main icon,
`python make_icon.py <output folder>` for the NB one.

## Summary (max 256 characters)

```
Adds a Nextbot game mode: survive rounds against nextbots, flat pictures that chase you down. Garry's Mod-style movement with bunny hopping, your own PNG/GIF nextbots and sounds, and multiplayer support.
```

## Description

Paste `description.md`. Its links already point to the GitHub repo (https://github.com/h4offc/nextbot-chase),
and the GIF at the top is loaded from the repo, so it shows up once the repo is public.

## Gallery

Upload the files from `gallery/` with these titles and descriptions. Mark `01-run.png` as **featured**
(it becomes the project's banner image).

| File | Title | Description |
|---|---|---|
| `01-run.png` | Run! | A round starts in a backrooms-style hall, and Toothy is already right behind you. |
| `02-look-back.png` | Don't look back | The screen edges turn red and shake as a nextbot closes in. |
| `03-jumpscare.png` | Caught | Get touched by a nextbot and it fills your screen. The jumpscare can be switched off. |
| `04-nextbots-outdoors.png` | Make your own nextbots | Any PNG or animated GIF can be a nextbot. These three were added through the in-game menu. |
| `05-create-world.png` | A game mode of its own | Pick "Nextbot" on the Create World screen. Other worlds are never affected. |
| `06-settings.png` | Settings | Nextbot speed, round length, head start, how many nextbots and how often. On a server, operators set them for everyone. |
| `07-nextbot-list.png` | Your nextbots | Drag and drop pictures onto the window to add them. GIFs are animated in game. |
| `08-edit-nextbot.png` | Edit a nextbot | Name, speed, size, picture, and its own chase and caught sounds. |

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
