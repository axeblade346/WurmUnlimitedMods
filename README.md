# Wurm Unlimited Mods and Tools

Tools and client mods for **Wurm Unlimited** by Axeblade.

**Downloads:** see [Releases](https://github.com/axeblade346/WurmUnlimitedMods/releases). Each project
has its own zip with everything needed to run it. This repository holds the source code.

| Project | What it is | Needs |
|---|---|---|
| [WU-Upscaler](WU-Upscaler) | Upscales the game's textures 2× (AI) into resource packs for `WurmLauncher\userpacks`, controlled from a page in your browser. | Windows, Python 3.9+, the beta client or the UserPacks mod |
| [WOM-Converter](WOM-Converter) | Converts the game's `.wom` models to `.obj` / `.glb` for Blender and back, with skeletons, animations, mappings.txt variants and texture upscaling, and turns `.png` / `.jpg` pictures into `.dds` textures. Includes the WOM Viewer. | Python 3.8+, numpy, Pillow |
| [WOM-Viewer](WOM-Viewer) | Model viewer in your browser for the game's models, animations, items and player outfits. Reads your own graphics.jar; works offline. | A browser (Python 3.8+ for the launcher) |
| [UserPacks](UserPacks) | Client mod: loads `WurmLauncher\userpacks` on the normal (non-beta) client, the same way the beta client does. [Download](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/UserPacks-1.0.1/UserPacks-1.0.1.zip) | Ago's client mod loader |
| [WaterDivining](WaterDivining) | Client mod: reads your pendulum readings with the tile you stood on and marks where the water source can be, on the surface and in caves, until one tile is left. [Download](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/WaterDivining-1.3.4/WaterDivining-1.3.4.zip) | Ago's client mod loader |
| [TileDetails](TileDetails) | Client mod (was CaveHeights): heights and slopes of tiles in the mouse-over text and drawn on the tile, water depth, and a road builder mode that marks tiles too steep for a highway. Remove the old CaveHeights mod first. [Download](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/TileDetails-2.0.3/TileDetails-2.0.3.zip) | Ago's client mod loader |
| [ModProfiles](ModProfiles) | Client mod: each character gets its own set of mods, userpacks and SkloGraphics settings; starts several players one after the other. 2.1 is not tested in the game yet. An add-on to [Mod Manager by Spike](https://sklotopolis.freeforums.net/thread/8221/mod-manager). [Download](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/ModProfiles-2.1/ModProfiles-2.1.zip) | Ago's client mod loader and [Spike's Mod Manager](https://sklotopolis.freeforums.net/thread/8221/mod-manager) |
| [PlayerLauncher](PlayerLauncher) | Windows tool: starts several of your characters one after the other, each with its own mods, and logs them in. [Download](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/PlayerLauncher-1.0.0/PlayerLauncher-1.0.0.zip) | [ModProfiles](ModProfiles) and what that needs |
| [AreaMarker](AreaMarker) | Client mod: marks an area of tiles on the ground: sermon area of an altar, spacing of guard towers, or any size you like. Only you see it. [Download](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/AreaMarker-1.0.3/AreaMarker-1.0.3.zip) | Ago's client mod loader |
| [SelfHelp](SelfHelp) | Client mod: `/sh <keyword>` in chat gives a short answer from the Self Help sheet, or opens the right Wurmpedia page; `/sh list` shows every keyword. Made for Sklotopolis. [Download](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/SelfHelp-1.0.10/SelfHelp-1.0.10.zip) | Ago's client mod loader |
| [Reminders](Reminders) | Client mod: tells you when it is time to pray, to meditate and to cast. The times are saved for each character and keep counting while you are logged out. [Download](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/Reminders-1.0.0/Reminders-1.0.0.zip) | Ago's client mod loader |
| [SkloPlanters](SkloPlanters) | Mod or userpack: pottery planters with nettles, woad, cocoa beans or mushrooms show the plant instead of a sack or "?". The mod also gives planted planters the icon of their plant. Download: [mod 0.4](https://github.com/axeblade346/WurmUnlimitedMods/raw/main/downloads/SkloPlantersMod-0.4.zip) (**FOR TESTING, USES UNLIMITED MODELS ONLY**) or [userpack 0.3](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/SkloPlanters-0.3/SkloPlanters-0.3.zip) (not tested in the game yet) | Mod: Ago's client mod loader. Userpack: the beta client or the UserPacks mod |

Downloads of the tools: [WU-Upscaler 1.6.2](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/WU-Upscaler-1.6.2/WU-Upscaler-1.6.2.zip), [WOM-Converter 7.10](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/WOM-Converter-7.10/WOM-Converter-7.10.zip), [WOM-Viewer 7.9.2](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/WOM-Viewer-7.9.2/WOM-Viewer-7.9.2.zip).

More mods are on the [beta branch](https://github.com/axeblade346/WurmUnlimitedMods/tree/beta) for testing. Code Names moved to the
[personal-testing branch](https://github.com/axeblade346/WurmUnlimitedMods/tree/personal-testing/CodeNames).

## Installing

- **Beta client:** some projects need it, or work best with it. [How to turn on the Wurm Unlimited beta branch in Steam](BETA-CLIENT.md), and how to go back.
- **Tools** (WU-Upscaler, WOM-Converter, WOM-Viewer): unzip anywhere outside the game folder and
  follow the README in the zip.
- **Mods** (UserPacks, WaterDivining, TileDetails, ModProfiles, SelfHelp, AreaMarker, Reminders): need [Ago's client mod loader](https://github.com/ago1024/WurmClientModLauncher).
  Copy the zip's `mods` folder into `WurmLauncher`. ModProfiles also needs [Mod Manager by Spike](https://sklotopolis.freeforums.net/thread/8221/mod-manager); install that first.
- **PlayerLauncher**: install ModProfiles first, then unzip everything into `WurmLauncher` and run `Launch_Players_Setup.bat`.
- **Userpacks** (the userpack form of SkloPlanters): copy the zip's `userpacks` folder into `WurmLauncher`.

## Building the mods from source

Compile against the jars of your own game (Java 8):

```
set WL=C:\Program Files (x86)\Steam\steamapps\common\Wurm Unlimited\WurmLauncher
set CP=%WL%\client.jar;%WL%\common.jar;%WL%\javassist.jar;%WL%\lib\client-modlauncher-parent-0.10.1.jar
javac -source 8 -target 8 -d build -cp "%CP%" UserPacks\src\userpacks\*.java
jar cf userpacks.jar -C build userpacks
```

Use `WaterDivining\src\axeblade\wurm\divining\*.java` with `divining.jar` / `-C build axeblade` the same way, and
`TileDetails\src` (both folders in it) with `tiledetails.jar` / `-C build axeblade -C build com`.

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
- Spike, for the idea of AreaMarker, and for [Mod Manager](https://sklotopolis.freeforums.net/thread/8221/mod-manager), which ModProfiles is an add-on to, made with Spike's permission.
- For WaterDivining: the Wurmpedia "Water divining" page for the pendulum messages, and bdew's compass mod
  (https://github.com/bdew-wurm/compass) for the position shown on the compass. No code was taken from them.

Wurm Unlimited is owned by Code Club AB. This project is not affiliated with Code Club AB.
