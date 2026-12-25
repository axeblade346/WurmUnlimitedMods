# Parts made by others, and credits

The [MIT licence](LICENSE) covers **Axeblade's own code** in this repository. It does not cover the parts below:
they belong to their makers and keep their own licences or terms. If you reuse something, credit all of its makers.

## Folders the MIT licence does not cover

- **[WOM-Converter](WOM-Converter)** and **[WOM-Viewer](WOM-Viewer)**: they build on BDEW's update of the original
  Code Club AB .wom converter (https://github.com/bdew-wurm/WOM-Converter), used with BDEW's permission. That code has
  no licence, so it can't be passed on under MIT. See the LICENSE.txt in each folder. The viewer's interface is modelled
  on Warlander's WOM Model Viewer and DeedPlanner 3.
- **[WaypointBeam](WaypointBeam)**: the original Waypoint Beam 1.0 is by Meredit (Locath on Discord, Delulu on
  Sklotopolis Infinity 6), used and published with her permission. See [WaypointBeam/CREDITS.txt](WaypointBeam/CREDITS.txt).

## Parts inside other folders

- **WU-Upscaler/womlib.py** comes from the WOM-Converter, so the same terms as WOM-Converter apply to it.
- **realesr-general-x4v3.npz** and **realesr-general-wdn-x4v3.npz** (WU-Upscaler, WOM-Converter): model weights from
  Real-ESRGAN, Copyright (c) 2021 Xintao Wang, BSD 3-Clause licence, see REALESRGAN_LICENSE.txt in those folders.
- **realesrgan-ncnn-vulkan** (the GPU engine): not included. The tools download it from the
  [Real-ESRGAN releases](https://github.com/xinntao/Real-ESRGAN) only when you ask them to. It keeps its own licence.
- **three.js** and OrbitControls, built into the WOM Viewer page: Copyright (c) 2010-2026 three.js authors, MIT licence,
  see THREEJS_LICENSE.txt.

## Needed, but not included

- Ago's client mod loader (https://github.com/ago1024/WurmClientModLauncher) and javassist: needed by all client mods.
- SkloGraphics and Wurm HUD Remastered: the compatibility fix works with both. None of their code is included.
- SkloGraphics by Dominikk: draws the spotlight of Lighthouse when it is installed. Not needed, not included, and none of
  its code is used.
- BDEW's action mod (https://github.com/bdew-wurm/action) and Wurm HUD Remastered: needed by Action Fix. None of their
  code is included.

## Wurm Unlimited

Wurm Unlimited and its game files are owned by Code Club AB. This project is not made by or affiliated with Code Club AB.
Anything the tools make from the game's files (for example upscaled texture packs) contains Code Club AB's art and is for
your own use.
