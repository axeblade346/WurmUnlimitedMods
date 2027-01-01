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

## Beta branch: mods for testing

**This is the `beta` branch.** These mods are here so others can test them before they go to `main`.
Ready-to-install zips are on the [Releases](https://github.com/axeblade346/WurmUnlimitedMods/releases) page, marked "Pre-release". Bugs and remarks: Axeblade, or an issue on this repository.

| Mod | Version | What it is | Download |
|---|---|---|---|
| [BML Style](BmlStyle) | 1.6.1 | A better look for server windows and chat; needed by the next two | [zip](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/BmlStyle-1.6.1/BmlStyle-1.6.1-beta.zip) |
| [Sermon Style](SermonStyle) | 0.7 | Easier-to-read Sklotopolis sermon tracker windows, Sermon and Event tab. Needs BML Style | [zip](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/SermonStyle-0.7/SermonStyle-0.7-beta.zip) |
| [Player Groups](PlayerGroups) | 1.4.1 | Mains and alts in matching colours, staff rank tags. Needs BML Style | [zip](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/PlayerGroups-1.4.1/PlayerGroups-1.4.1-beta.zip) |
| [Autorun Lock](AutorunLock) | 1.5.5 | Autorun that keeps a straight line, also riding and driving, stops at slopes, gaps, deep water, thorn bushes and ore veins, follows highways and bridges, rides and sails | [zip](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/AutorunLock-1.5.5/AutorunLock-1.5.5-beta.zip) |
| [Waypoint Beam](WaypointBeam) | 2.7.0 | A beam of light on a tile you choose, with highway navigation, named places and a route to the waypoint on SkloGraphics' map (original 1.0 by Meredit / Delulu) | [zip](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/WaypointBeam-2.7.0/WaypointBeam-2.7.0-beta.zip) |
| [SkloGraphics & Wurm HUD Remastered Compatibility Fix](RemasterFix) | 1.0.2 | Lets SkloGraphics and Wurm HUD Remastered work together (neither is included). 1.0.2 is not tested in the game yet | [zip](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/RemasterFix-1.0.2/RemasterFix-1.0.2-beta.zip) |
| [Action Fix](ActionFix) | 1.0.0 | Makes bdew's action mod (`act` and its key binds) work with Wurm HUD Remastered (neither is included) | [zip](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/ActionFix-1.0.0/ActionFix-1.0.0-beta.zip) |
| [Lighthouse](Lighthouse) | 1.2.1 | A lit streetlamp renamed to "Lighthouse" gets 1 to 8 turning beams of light that you can see from far away, and can pulse. All settings in a window | [zip](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/Lighthouse-1.2.1/Lighthouse-1.2.1-beta.zip) |
| [Assisted Continue Crafting](AssistedContinueCrafting) | 1.4.1 | Fills the crafting window with the next component an unfinished item needs (turned off by default) | [zip](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/AssistedContinueCrafting-1.4.1/AssistedContinueCrafting-1.4.1-beta.zip) |

**Bundles:** [BML Style + Sermon Style + Player Groups](https://github.com/axeblade346/WurmUnlimitedMods/releases/tag/BmlBundle-1.1) and [Autorun Lock + Waypoint Beam](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/WaypointBeam-2.7.0/AutorunLock-WaypointBeam-bundle-1.2-beta.zip).

Cave Heights is finished and moved to main, now called [Tile Details](https://github.com/axeblade346/WurmUnlimitedMods/tree/main/TileDetails).

Mods with only a settings window (GUI) come turned off: their settings file ends in `.properties_disabled`.
Rename it to `.properties` (game closed) to turn the mod on.

## Installing

- **Tools** (WU-Upscaler, WOM-Converter, WOM-Viewer): unzip anywhere outside the game folder and
  follow the README in the zip.
- **Mods** (UserPacks, WaterDivining): need [Ago's client mod loader](https://github.com/ago1024/WurmClientModLauncher).
  Copy the zip's `mods` folder into `WurmLauncher`.

## Building the mods from source

Compile against the jars of your own game (Java 8):

```
set WL=C:\Program Files (x86)\Steam\steamapps\common\Wurm Unlimited\WurmLauncher
set CP=%WL%\client.jar;%WL%\common.jar;%WL%\javassist.jar;%WL%\lib\client-modlauncher-parent-0.10.1.jar
javac -source 8 -target 8 -d build -cp "%CP%" UserPacks\src\userpacks\*.java
jar cf userpacks.jar -C build userpacks
```

Use `WaterDivining\src\axeblade\wurm\divining\*.java` with `divining.jar` / `-C build axeblade` the same way.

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
- Dominikk, whose SkloGraphics draws the spotlight of the Lighthouse mod.
- BDEW and chamomilo, whose action mod and Wurm HUD Remastered the Action Fix works with.
- Ago, for the Wurm Unlimited client mod loader.
- For WaterDivining: the Wurmpedia "Water divining" page for the pendulum messages, and bdew's compass mod
  (https://github.com/bdew-wurm/compass) for the position shown on the compass. No code was taken from them.

Wurm Unlimited is owned by Code Club AB. This project is not affiliated with Code Club AB.
