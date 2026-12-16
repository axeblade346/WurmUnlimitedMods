Cave Heights ( V#: 1.0.1 ) by Axeblade
======================================

Cave ceilings have no tile corners or borders to pick, so you can't see their heights or slopes in game.
This mod adds them to the mouse-over text of a cave ceiling. The game already keeps these heights to draw
the cave; the mod only shows them. Nothing is sent to the server.

Hover over a cave ceiling :
  Ceiling corners : NW 150   NE 152
  Ceiling corners : SW 148   SE 150
  From floor : NW 30   NE 32
  From floor : SW 28   SE 30
  Ceiling slopes : N 2   E 2   S 2   W 2      ("flat" when all four are level)

All heights are in dirt, the same units the game uses for slopes. From floor = ceiling minus floor at that corner.
Slopes are the difference between the two corners of each border (N, E, S, W), like the game's border slopes.
North is up on the map, east to the right. Cave floors are left as they are: the game already shows their
corners and slopes.

Only tiles near you have height data; further away nothing is added.

Console (F1) :
- caveheights : shows whether it's on
- caveheights on / caveheights off

Setting in mods\caveheights.properties : enabled.

Install : copy the mods folder from the zip into your WurmLauncher folder, so you get
mods\caveheights.properties and mods\caveheights\caveheights.jar. Restart the game.
