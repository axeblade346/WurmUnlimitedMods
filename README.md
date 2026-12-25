# Wurm Unlimited Mods and Tools

Tools and client mods for **Wurm Unlimited** by Axeblade.

**Downloads:** see [Releases](https://github.com/axeblade346/WurmUnlimitedMods/releases). Each project
has its own zip with everything needed to run it. This repository holds the source code.

| Project | What it is | Needs |
|---|---|---|
| [WU-Upscaler](WU-Upscaler) | Upscales the game's textures 2× (AI) into resource packs for `WurmLauncher\userpacks`, controlled from a page in your browser. | Windows, Python 3.9+, the beta client or the UserPacks mod |
| [WOM-Converter](WOM-Converter) | Converts the game's `.wom` models to `.obj` / `.glb` for Blender and back, with skeletons, animations, mappings.txt variants and texture upscaling. Includes the WOM Viewer. | Python 3.8+, numpy, Pillow |
| [WOM-Viewer](WOM-Viewer) | Model viewer in your browser for the game's models, animations, items and player outfits. Reads your own graphics.jar; works offline. | A browser (Python 3.8+ for the launcher) |
| [CodeNames](CodeNames) | Client mod: the hover tooltip shows the code name of what is under the mouse (`img.texture.cave.marble`, `model.rune.magranon.rift crystal.cherrywood.`) and the file it was loaded from. | Ago's client mod loader |
| [UserPacks](UserPacks) | Client mod: loads `WurmLauncher\userpacks` on the normal (non-beta) client, the same way the beta client does. | Ago's client mod loader |
| [WaterDivining](WaterDivining) | Client mod: reads your pendulum readings with the tile you stood on and marks where the water source can be, on the surface and in caves, until one tile is left. | Ago's client mod loader |
| [CaveHeights](CaveHeights) | Client mod: adds the corner heights, the height above the floor and the slopes of a cave ceiling to its mouse-over text, which the game never shows. | Ago's client mod loader |

## Beta branch: mods for testing

**This is the `beta` branch.** These mods are here so others can test them before they go to `main`.
Ready-to-install zips are in [downloads](downloads). Bugs and remarks: Axeblade, or an issue on this repository.

| Mod | Version | What it is | Download |
|---|---|---|---|
| [BML Style](BmlStyle) | 1.6.1 | A better look for server windows and chat; needed by the next two | [zip](downloads/BmlStyle-1.6.1-beta.zip) |
| [Sermon Style](SermonStyle) | 0.7 | Easier-to-read Sklotopolis sermon tracker windows, Sermon and Event tab. Needs BML Style | [zip](downloads/SermonStyle-0.7-beta.zip) |
| [Player Groups](PlayerGroups) | 1.4 | Mains and alts in matching colours, staff rank tags. Needs BML Style | [zip](downloads/PlayerGroups-1.4-beta.zip) |
| [Autorun Lock](AutorunLock) | 1.5.3 | Autorun that keeps a straight line, stops at slopes, gaps, deep water and thorn bushes, follows highways and bridges, rides and sails | [zip](downloads/AutorunLock-1.5.3-beta.zip) |
| [Waypoint Beam](WaypointBeam) | 2.5.2 | A beam of light on a tile you choose, with highway navigation and named places (original 1.0 by Meredit / Delulu) | [zip](downloads/WaypointBeam-2.5.2-beta.zip) |
| [SkloGraphics & Wurm HUD Remastered Compatibility Fix](RemasterFix) | 1.0.1 | Lets SkloGraphics and Wurm HUD Remastered work together (neither is included) | [zip](downloads/RemasterFix-1.0.1-beta.zip) |
| [Cave Heights](CaveHeights) | 1.3.0 | Corner heights and slopes of cave ceilings and floors, and water depth, in the mouse-over text | [zip](downloads/CaveHeights-1.3.0-beta.zip) |
| [Assisted Continue Crafting](AssistedContinueCrafting) | 1.4.1 | Fills the crafting window with the next component an unfinished item needs (turned off by default) | [zip](downloads/AssistedContinueCrafting-1.4.1-beta.zip) |
| [Sklo Planters](SkloPlanters) | 0.1 | Old beta copy. The new version 0.2 is on [main](https://github.com/axeblade346/WurmUnlimitedMods/tree/main/SkloPlanters) | [zip](downloads/SkloPlanters-0.1-beta.zip) |

**Bundles:** [BML Style + Sermon Style + Player Groups](downloads/BmlStyle-SermonStyle-PlayerGroups-bundle-beta.zip) and [Autorun Lock + Waypoint Beam](downloads/AutorunLock-WaypointBeam-bundle-beta.zip).

Mods with only a settings window (GUI) come turned off: their settings file ends in `.properties_disabled`.
Rename it to `.properties` (game closed) to turn the mod on.

## Installing

- **Tools** (WU-Upscaler, WOM-Converter, WOM-Viewer): unzip anywhere outside the game folder and
  follow the README in the zip.
- **Mods** (CodeNames, UserPacks, WaterDivining, CaveHeights): need [Ago's client mod loader](https://github.com/ago1024/WurmClientModLauncher).
  Copy the zip's `mods` folder into `WurmLauncher`.

## Building the mods from source

Compile against the jars of your own game (Java 8):

```
set WL=C:\Program Files (x86)\Steam\steamapps\common\Wurm Unlimited\WurmLauncher
set CP=%WL%\client.jar;%WL%\common.jar;%WL%\javassist.jar;%WL%\lib\client-modlauncher-parent-0.10.1.jar
javac -source 8 -target 8 -d build -cp "%CP%" CodeNames\src\codenames\*.java
jar cf codenames.jar -C build codenames
```

Use `UserPacks\src\userpacks\*.java` and `userpacks.jar` / `-C build userpacks` the same way, and
`WaterDivining\src\axeblade\wurm\divining\*.java` with `divining.jar` / `-C build axeblade`, and
`CaveHeights\src\axeblade\wurm\caveheights\*.java` with `caveheights.jar` / `-C build axeblade`.

## Licence

**[MIT](LICENSE): please use the code to make your own mods better.** All that is needed is:

1. credit to **all** the makers of the mod you use code from (they are named in its readme or credits file), and
2. a note that their code is under the MIT licence (keep the [LICENSE](LICENSE) text with it).

The MIT licence covers Axeblade's own code. WOM-Converter, WOM-Viewer and Waypoint Beam are not under MIT, because they contain other people's work, and a few
files elsewhere belong to others too: see [THIRD-PARTY.md](THIRD-PARTY.md).

## Contact

Bugs and questions: **Axeblade**, axeblade346 on the Sklotopolis forums,
axeblade on the Wurm modding Discord, or an issue on this repository.

## Credits

- BDEW, for his update of the original Code Club AB .wom converter (https://github.com/bdew-wurm/WOM-Converter),
  which the WOM tools build on.
- Warlander, for the WOM Model Viewer and DeedPlanner 3 that the viewer is modelled on.
- Xintao Wang and contributors, for Real-ESRGAN.
- Meredit (Locath on Discord, Delulu on Sklotopolis), for the original Waypoint Beam 1.0.
- Dominikk (SkloGraphics) and chamomilo (Wurm HUD Remastered), whose mods the compatibility fix works with.
- Ago, for the Wurm Unlimited client mod loader.
- For WaterDivining: the Wurmpedia "Water divining" page for the pendulum messages, and bdew's compass mod
  (https://github.com/bdew-wurm/compass) for the position shown on the compass. No code was taken from them.

Wurm Unlimited is owned by Code Club AB. This project is not affiliated with Code Club AB.
