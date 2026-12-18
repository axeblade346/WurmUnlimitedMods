Cave Heights ( V#: 1.1.0 ) by Axeblade
======================================

Cave ceilings have no tile corners or borders to pick, so you can't see their heights or slopes in game.
This mod adds them to the mouse-over text of a cave ceiling. Since 1.1.0 it does the same for built
floors, roofs and bridges: their level, their height and how high they are above the ground under them.
The game already keeps these heights to draw the world; the mod only shows them. Nothing is sent to the server.

Hover over a cave ceiling :
  Ceiling corners : NW 150   NE 152
  Ceiling corners : SW 148   SE 150
  From floor : NW 30   NE 32
  From floor : SW 28   SE 30
  Ceiling slopes : N 2   E 2   S 2   W 2      ("flat" when all four are level)

Hover over a floor (house floors, stairs, ramps, also floors in caves) :
  Floor level : 2   (60 over NW corner)
  Floor height : 1294
  Above ground : NW 60   NE 58
  Above ground : SW 63   SE 61
  Ground slopes : N 2   E 3   S 2   W 3

Hover over a roof : the same lines, starting with "Roof level" and "Roof height".

Hover over a bridge part :
  Bridge corners : NW 1240   NE 1240
  Bridge corners : SW 1246   SE 1246
  Bridge slopes : N 0   E 6   S 0   W 6
  Above ground : NW 85   NE 87
  Above ground : SW 120   SE 118

All heights are in dirt (0.1 m), the same units the game uses for slopes. North is up on the map, east to the right.

Ceilings : From floor = ceiling minus cave floor at that corner. Slopes are the difference between the two
corners of each border (N, E, S, W), like the game's border slopes. Cave floors are left as they are: the game
already shows their corners and slopes.

Floors and roofs : the server places a floor or roof flat, a number of dirt above the tile's north-west corner
(the "over NW corner" number). Floor level is that number divided by 30 (one storey is 3 m), the same way the
server counts it, so 0 is the ground floor. Floor height = NW ground corner + that number. Above ground = floor
height minus the ground (or cave floor) at each corner. Ground slopes are the slopes of the tile under the floor,
which you can't pick while the floor is there. For stairs and ramps the numbers are for the bottom (where the
tile sits), not the top. For roofs it is where the roof sits on the walls, not its peak.

Bridges : bridge parts can slope, so each corner is shown, worked out the same way the client draws the bridge.

Only tiles near you have height data; further away the height lines are left out.

Console (F1) :
- caveheights : shows what is on
- caveheights on / caveheights off            (the whole mod)
- caveheights floors on / caveheights floors off   (floors and roofs)
- caveheights bridges on / caveheights bridges off

Settings in mods\caveheights.properties : enabled, floors, bridges (true or false).

Install : copy the mods folder from the zip into your WurmLauncher folder, so you get
mods\caveheights.properties and mods\caveheights\caveheights.jar. Restart the game.
Updating from 1.0.x : replace both files (the new properties file has the floors and bridges settings).
