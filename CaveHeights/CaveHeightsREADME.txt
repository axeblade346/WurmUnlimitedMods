Cave Heights ( V#: 1.2.0 ) by Axeblade
======================================

Shows the corner heights and slopes of cave ceilings and cave floors in their mouse-over text.
The game already keeps these heights to draw the cave; the mod only shows them. Nothing is sent to the server.

Hover over a cave ceiling :
  Ceiling corners : NW 150   NE 152
  Ceiling corners : SW 148   SE 150
  From floor : NW 30   NE 32
  From floor : SW 28   SE 30
  Ceiling slopes : N 2   E 2   S 2   W 2      ("flat" when all four are level)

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

Any tile (show=all) also adds :
- Cave walls : the ceiling corners, floor corners, floor to ceiling and slopes of the open tile in front of the wall.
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
- caveheights : shows what is on
- caveheights on / caveheights off                     (the whole mod)
- caveheights show ceiling / floor / both / all        (both = cave ceilings and cave floors)
- caveheights floors on / caveheights floors off       (built floors and roofs)
- caveheights bridges on / caveheights bridges off

Settings in mods\caveheights.properties : enabled, show, floors, bridges.

Install : copy the mods folder from the zip into your WurmLauncher folder, so you get
mods\caveheights.properties and mods\caveheights\caveheights.jar. Restart the game.
Updating : replace both files. 1.1.0 had built floors and bridges on; they are now off by default.
