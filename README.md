# Wurm Unlimited Mods and Tools

Tools and client mods for **Wurm Unlimited** by Axeblade.

**Downloads:** see [Releases](https://github.com/axeblade346/WurmUnlimitedMods/releases). Each project
has its own zip with everything needed to run it. This repository holds the source code.

| Project | What it is | Needs |
|---|---|---|
| [WU-Upscaler](WU-Upscaler) | Upscales the game's textures 2× (AI) into resource packs for `WurmLauncher\userpacks`, controlled from a page in your browser. [Download](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/WU-Upscaler-1.6.2/WU-Upscaler-1.6.2.zip) | Windows, Python 3.9+, the beta client or the UserPacks mod |
| [WOM-Converter](WOM-Converter) | Converts the game's `.wom` models to `.obj` / `.glb` for Blender and back, with skeletons, animations, mappings.txt variants and texture upscaling. Includes the WOM Viewer. | Python 3.8+, numpy, Pillow |
| [WOM-Viewer](WOM-Viewer) | Model viewer in your browser for the game's models, animations, items and player outfits. Reads your own graphics.jar; works offline. | A browser (Python 3.8+ for the launcher) |
| [UserPacks](UserPacks) | Client mod: loads `WurmLauncher\userpacks` on the normal (non-beta) client, the same way the beta client does. [Download](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/UserPacks-1.0.1/UserPacks-1.0.1.zip) | Ago's client mod loader |
| [WaterDivining](WaterDivining) | Client mod: reads your pendulum readings with the tile you stood on and marks where the water source can be, on the surface and in caves, until one tile is left. [Download](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/WaterDivining-1.3.4/WaterDivining-1.3.4.zip) | Ago's client mod loader |
| [CaveHeights](CaveHeights) | Client mod: corner heights and slopes of cave ceilings, floors and side walls, and how deep the water is, in the mouse-over text and drawn on the tile itself. [Download](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/CaveHeights-1.5.1/CaveHeights-1.5.1.zip) | Ago's client mod loader |

## Personal-testing branch: NOT for general use

**This is the `personal-testing` branch. These mods are for personal use or testing only:** unfinished,
proofs of concept, or made for one person's own setup. Use them at your own risk. Zips are on the [Releases](https://github.com/axeblade346/WurmUnlimitedMods/releases) page, marked "Pre-release".

| Mod | Version | What it is | Download |
|---|---|---|---|
| [Guard Gear](GuardGear) | 0.6.1 | Tower guards shown with the gear they really wear (proof of concept, turned off by default) | [release](https://github.com/axeblade346/WurmUnlimitedMods/releases/tag/GuardGear-0.6.1) |
| [GM exec](GMExec) | 1.1.1 | Sends a console exec file's GM `#` lines one at a time; with the Guard Gear test item sets | [release](https://github.com/axeblade346/WurmUnlimitedMods/releases/tag/GMExec-1.1.1) |
| [Code Names](CodeNames) | 1.3.1 | Shows the code name of what is under the mouse, and the file it was loaded from, in the hover text (moved here from `main`) | [release](https://github.com/axeblade346/WurmUnlimitedMods/releases/tag/CodeNames-1.3.1) |
| [Texture Swap](TextureSwap) | 1.1.3 | Swap any texture or model for another one, also from the right-click menu of a creature. 1.1.3 is not tested in the game yet | [release](https://github.com/axeblade346/WurmUnlimitedMods/releases/tag/TextureSwap-1.1.3) |
| [Animal Colour](AnimalColour) | 0.1.3 (retired) | **Retired, no longer updated.** Colours animals on your screen by name or creature id (turned off by default) | [release](https://github.com/axeblade346/WurmUnlimitedMods/releases/tag/AnimalColour-0.1.3) |
| [Road Planner](RoadPlanner) | 2.0.1 | Saves readings and surface heights for road planning, plus the web viewer (turned off by default) | [release](https://github.com/axeblade346/WurmUnlimitedMods/releases/tag/RoadPlanner-2.0.1) |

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

The MIT licence covers Axeblade's own code. WOM-Converter and WOM-Viewer are not under MIT, because they contain other people's work, and a few
files elsewhere belong to others too: see [THIRD-PARTY.md](THIRD-PARTY.md).

## Contact

Bugs and questions: **Axeblade**, axeblade346 on the Sklotopolis forums,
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
