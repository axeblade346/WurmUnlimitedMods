# Area Marker 1.0.3

Client mod for Wurm Unlimited: marks an area of tiles on the ground with a thin line round it, in the colour you pick.
Right-click an altar for its sermon area, a guard or archery tower for how near the next one may stand, or any item or
tile for an area of your own size, shape and colour. Console (F1): `area`.

![The Area Marker window, with a green outline of the area on the ground behind it](screenshots/window.png)

The outlines show on the surface only, and tiles more than 60 tiles from you are left out until you come closer.
New since 1.0.1: thin lines that also show right with SkloGraphics, where 1.0.1 drew thick black bands. They are drawn the way
the game draws its own mouse-over outline, as bdew's Scanner does. Thanks to encode32 for WurmEsp (MIT).

Client side only: nothing is sent to the server, and only you see the marks. Idea by Spike.

Full description: [AreaMarker-README.txt](AreaMarker-README.txt). Settings: [mods/areamarker.properties](mods/areamarker.properties).
Credits: [CREDITS.txt](CREDITS.txt).

**Download:** [AreaMarker-1.0.3.zip](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/AreaMarker-1.0.3/AreaMarker-1.0.3.zip). Copy the zip's `mods` folder into `WurmLauncher` (game closed).
Needs [Ago's client mod loader](https://github.com/ago1024/WurmClientModLauncher).

**Licence:** [MIT](../LICENSE). Use the code in your own mods; just credit all the makers and note that their code is under the MIT licence.
