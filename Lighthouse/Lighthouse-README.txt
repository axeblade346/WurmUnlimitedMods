Lighthouse 1.0.2, by Axeblade (axeblade346)
A client mod for Wurm Unlimited : a lit streetlamp with the right name becomes a lighthouse with a turning light.

HOW TO USE IT
Place a streetlamp, light it and rename it to Lighthouse. "Lighthouse North" or "lighthouse 2" works as well.
All four street lamps work, in every metal and colour : lamp, hanging lamp, torch lamp and imperial street lamp.
Renaming it back, or putting the lamp out, turns the lighthouse off. Only players with this mod see the turning light.

WHAT YOU SEE
1. A turning beam in the air, and a flash when it passes you. This is the part you see from far away.
2. A soft glow that goes round the lamp together with the beam.
3. A spotlight that sweeps over the ground and walls. It is SkloGraphics' own spotlight, so it needs SkloGraphics 1.1 or
   newer with its vehicle lamps or flashlight on. Without it, the soft glow is larger and brighter instead.

REMEMBERED LIGHTHOUSES
The server only sends lamps that are near you. The mod remembers lighthouses you have passed and keeps showing their beam
from farther away, so you can steer by them at sea. If one goes out or is moved while you are away, you only notice when
you come near it again. To turn this off : lighthouse rememberLighthouses false
They are kept in mods/lighthouse/lighthouses.txt, for each server.

CONSOLE
lighthouse                      what is on, how many are remembered, and what the mod sees
                                of each street lamp near you
lighthouse on / off             the whole mod
lighthouse forget               forgets the remembered lighthouses of this server
lighthouse reload               reads mods/lighthouse.properties again
lighthouse turnSeconds 20       changes any setting at once and saves it, such as beams, colour, beamLength, beamBrightness

All settings are explained in mods/lighthouse.properties.

CHANGES
1.0.2  Fixed : a lit lamp was still seen as not lit. The mod now goes by "(lit)" in the name and the lamp's own flame,
       and the light starts at the flame.
1.0.1  Fixed : no lamp ever lit up as a lighthouse, because the mod looked for a sign of a lit lamp the server does not send.
       A lighthouse that is out by day stays remembered.
1.0.0  First version.

INSTALL
Close the game, then put the contents of the zip in the WurmLauncher folder.

CREDITS
The spotlight is drawn by SkloGraphics, made by Dominikk. SkloGraphics is not included and none of its code is used here.

Licence: MIT. You may use the code in your own mods: credit all the makers and say their code is under the MIT
licence (keep the licence text with it). Code: https://github.com/axeblade346/WurmUnlimitedMods
