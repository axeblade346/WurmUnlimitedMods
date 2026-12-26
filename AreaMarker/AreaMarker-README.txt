Area Marker 1.0.3 - by Axeblade, idea by Spike
=================================================
Marks an area of tiles on the ground, the same way the game shows highway protection.
Client side only: nothing is sent to the server, only you see the marks.
Works on the Legacy and the Modern renderer, and with "Outline picking" off (it draws no outlines or lines).

Right-click menu (Area Marker submenu)
  Altar        > Show sermon area    7 x 7 gold = where listeners count (1 tile safety margin),
                                     9 x 9 blue ring = where the sermon's event messages reach.
                                     Centred on the tile under the middle of the altar.
  Guard tower  > Show tower spacing  red ring = last tiles still too near for another tower (49 out),
  Archery tower                      cyan ring = first tiles where the next tower may go (50 out; archery 20).
                                     The server checks a square (east-west and north-south), same layer only.
  Any item or tile > Show area...    a window asks for the range (4 = 9 x 9), shape and colour.
  Clear this area / Clear all areas

The Show area window starts closed and remembers whether it was open when you log out, like the game's windows.

Console
  area                                   help
  area here <range> [square|circle|outline]   area around the tile you stand on
  area sermon | area tower               sermon area / tower spacing around your tile
  area list | area clear                 list / remove all areas
  area gui                               open the Show area window for your tile

Settings : mods/areamarker.properties (sizes, colours, opacity).

1.0.2 : areas are outlined with thin lines in their own colour (1.0.1 used the game's tile frame, which drew thick
black bands with SkloGraphics). The lines are drawn the way encode32's WurmEsp draws its tile marks (MIT licence,
github.com/encode32/WurmEspRevisited); thanks to encode32.

1.0.3 : the outline is drawn the way the game draws its own mouse-over tile outline (three passes), like
bdew's Scanner does; 1.0.2 drew only one pass and nothing showed. Surface areas only; tiles more than 60 tiles
from you are left out until you come closer.

Notes
- The game only knows the height of tiles it has loaded. Far tiles of a big ring may sit at the wrong height
  until you walk closer; the marks are rebuilt when you walk 16 tiles and when the game shifts its map origin.
- Areas are cleared when you log out or change server.
- Upper floors and bridges: the area is drawn at the floor/bridge height of the item.

Install: copy areamarker.properties, AreaMarker-README.txt and the areamarker folder into WurmLauncher\mods
(with the game client closed).

Licence: MIT. You may use the code in your own mods: credit all the makers and say their code is under the MIT
licence (keep the licence text with it). Code: https://github.com/axeblade346/WurmUnlimitedMods
