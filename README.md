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

| Mod | Version | What it is |
|---|---|---|
| [Cave Heights](CaveHeights) | 1.2.0 | Corner heights and slopes of cave ceilings and cave floors in the mouse-over text; optional floors, roofs and bridges |
| [Autorun Lock](AutorunLock) | 1.3 | Autorun that keeps a straight line, stops at slopes, gaps and deep water, follows highways and bridges, rides and sails |
| [Waypoint Beam](WaypointBeam) | 2.3 | A beam of light on a tile you choose, with highway navigation and named places (original 1.0 by Meredit / Delulu) |
| [Sermon Style](SermonStyle) | 0.2 | Easier-to-read Sklotopolis sermon tracker windows and Sermon chat tab |
| [Assisted Continue Crafting](AssistedContinueCrafting) | 1.4.0 | Fills the crafting window with the next component an unfinished item needs (turned off by default) |
| [Sklo Planters](SkloPlanters) | 0.1 | Userpack: pottery planters with nettles, woad, cocoa beans or mushrooms show a planter instead of a sack |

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

**All rights reserved.** You may use the release files for your own Wurm Unlimited play. Copying,
changing, reusing or redistributing the code needs my written permission first. See [LICENSE](LICENSE),
which also lists the parts made by others (Real-ESRGAN model weights, three.js) and their licences.

## Contact

Bugs, questions and permission requests: **Axeblade**, axeblade346 on the Sklotopolis forums,
axeblade on the Wurm modding Discord, or an issue on this repository.

## Credits

- BDEW, for his update of the original Code Club AB .wom converter (https://github.com/bdew-wurm/WOM-Converter),
  which the WOM tools build on.
- Warlander, for the WOM Model Viewer and DeedPlanner 3 that the viewer is modelled on.
- Xintao Wang and contributors, for Real-ESRGAN.
- Ago, for the Wurm Unlimited client mod loader.
- For WaterDivining: the Wurmpedia "Water divining" page for the pendulum messages, and bdew's compass mod
  (https://github.com/bdew-wurm/compass) for the position shown on the compass. No code was taken from them.

Wurm Unlimited is owned by Code Club AB. This project is not affiliated with Code Club AB.
