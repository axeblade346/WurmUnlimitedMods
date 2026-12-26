Tile Details ( V#: 2.0.3 ) by Axeblade
======================================
(Cave Heights until 1.5.1. The old caveheights commands still work.)

2.0.2 : /td ... also works typed in chat (answers show in the Event tab). Steep tiles get a thin line round them
in the border colour (2.0.1 drew thick black bands). The numbers are drawn behind windows, not over them.
The border lines are drawn the way encode32's WurmEsp draws its tile marks (MIT licence,
github.com/encode32/WurmEspRevisited); thanks to encode32.

2.0.3 : the steep tile outlines are drawn the way the game draws its own mouse-over tile outline (three passes),
like bdew's Scanner does; 2.0.2 drew only one pass and nothing showed. Outlines show on the surface; in caves only
the numbers show.

Road builder mode (new in 2.0.0) : type td road (or td roadbuilder) in the console, or tick it in the window.
  The corner heights (light yellow) and border slopes (light blue) are drawn on the tiles ahead of you : your own
  row plus 5 rows in front, 5 tiles wide (your line and 2 tiles either side), so 5 wide x 6 long. Ahead is the way
  you face, rounded to the nearest 45 degrees; facing NE, SE, SW or NW it is a slanted band of whole tiles.
  Outside it uses the ground, in a cave the cave floor. A corner or border shared by two tiles is shown once.
  Every tile in that area that is too steep for a highway gets a thin red border : a tile is steep when any of its
  four border slopes is over 20, or its highest corner minus its lowest corner is over 20. Exactly 20 is fine
  (highways allow 20). The limit, the size of the area and the border can be changed in the window.

The window : td gui, or Tile Details in the Options menu. It starts closed and the game remembers whether it was
  open. It has every switch of the mod, road builder, and the text colours (R G B or HEX, with a sample in that
  colour). Changes work at once; Save writes them to mods\tiledetails.properties. Defaults puts back the mod's own.


Shows the corner heights and slopes of cave ceilings and cave floors in their mouse-over text, and how deep
the water is over tiles below the water line, on the surface and in caves.
The game already keeps these heights to draw the cave; the mod only shows them. Nothing is sent to the server.

Hover over a cave ceiling :
  Ceiling corners : NW 150   NE 152
  Ceiling corners : SW 148   SE 150
  From floor : NW 30   NE 32
  From floor : SW 28   SE 30
  Ceiling slopes : N 2   E 2   S 2   W 2      ("flat" when all four are level)

Numbers on the tile (overlay=true) : the tile under the mouse also gets its numbers drawn on it, in the
game world. Each corner's height sits just inside that corner (light yellow) and each border's slope sits
in the middle of that border (light blue), so you can read them where they are. On the surface these are the
ground heights, on a cave floor the floor heights and on a cave ceiling the ceiling heights. On a cave side
wall you get the floor (yellow) and ceiling (orange) of its two corners and both slopes in the middle of
the edge. The text has a dark outline so it reads on snow, sand and rock. Switch it off with overlay=false
or td overlay off.

Hover over a cave side wall (walls=true) : the heights along the edge where the wall meets the open tile in
front of it. For a wall on the north side of the tile you stand on :
  Wall edge : N side, corners NW / NE
  Floor : NW 120   NE 121
  Ceiling : NW 150   NE 152
  Floor to ceiling : NW 30   NE 31
  Edge slopes : floor 1   ceiling 2
  Water depth : NW 20   NE 5          (only when the floor there is under water)
An east wall uses corners NE / SE, a south wall SW / SE and a west wall NW / SW.

Hover over a cave floor :
  Floor corners : NW 120   NE 120
  Floor corners : SW 120   SE 120
  To ceiling : NW 30   NE 32
  To ceiling : SW 28   SE 30
  Floor slopes : flat

All heights are in dirt (0.1 m), the same units the game uses for slopes. From floor and To ceiling are both the
ceiling minus the floor at that corner. Slopes are the difference between the two corners of each border
(N, E, S, W), like the game's border slopes. North is up on the map, east to the right.
Only tiles near you have cave height data; further away nothing is added.

Water depth (water=true) :
Hover over a tile below the water line, on the surface or in a cave, and the mod adds :
  Water depth : NW 12   NE 8
  Water depth : SW 15   SE dry
  Deepest : 15
A corner above the water line shows "dry"; a tile that is dry all round gets no water lines. On the surface it also
works on a tile border ("Water depth : W 12   E 8" for a north border, "N 12   S 15" for a west border) and on a
tile corner ("Water depth : 12"). In caves it is added under the cave floor and cave ceiling lines (the depth is
over the cave floor), and under the wall edge lines. Depth is in dirt: 10 dirt is 1 m.
The water line is 0, as on every Wurm Unlimited map: there are no lakes above sea level. Water depth shows
whatever the show setting is.

Any tile (show=all) also adds :
- Mine doors : the ceiling corners, floor corners, floor to ceiling and slopes of the tile in front of the door.
  (And side walls with walls=false, as before 1.4.0.)
- Surface tiles : "Ground corners" and "Ground slopes".
Tile borders and tile corners are left as the game shows them.

Built floors and bridges (off unless you switch them on) :
- floors=true : house floors and roofs show their level, height, height above the ground and the ground slopes.
  Level 0 is the ground floor. For stairs the numbers are for the bottom, for roofs where the roof sits on the walls.
- bridges=true : bridge parts show their corner heights, slopes and height above the ground.

Livemap : newer versions of Axeblade's Livemap have the same ceiling lines built in. When those are on, this mod
leaves the ceiling to Livemap, so the lines show once. To hide the ceiling lines, also type
livemap caveheights off in the console.

Console (F1), until you restart the game :
- td : shows what is on
- td on / td off                     (the whole mod)
- td show ceiling / floor / both / all        (both = cave ceilings and cave floors)
- td overlay on / td overlay off     (numbers on the tile)
- td walls on / td walls off         (wall edge)
- td water on / td water off         (water depth)
- td floors on / td floors off       (built floors and roofs)
- td bridges on / td bridges off
- td gui                             (the window)
- td road / td roadbuilder [on|off]  (road builder; without on or off it switches)
- td steep on / td steep off         (red border round steep tiles)
- td limit 20                        (steeper than this is marked)
- td save                            (keep the settings in mods\tiledetails.properties)

Settings in mods\tiledetails.properties : enabled, show, overlay, walls, water, floors, bridges,
road, roadAhead, roadWide, steep, steepLimit and the colours (colourHeight, colourSlope, colourCeiling,
colourSteep, colourOutline as R,G,B).

Install : copy the mods folder from the zip into your WurmLauncher folder, so you get
mods\tiledetails.properties and mods\tiledetails\tiledetails.jar. Restart the game.
Coming from Cave Heights : copy your settings from mods\caveheights.properties into tiledetails.properties, then
rename caveheights.properties to caveheights.properties_disabled so the two don't both run.

Licence: MIT. You may use the code in your own mods: credit all the makers and say their code is under the MIT
licence (keep the licence text with it). Code: https://github.com/axeblade346/WurmUnlimitedMods
