# Cave Heights 1.5.1

Client mod for Wurm Unlimited (Ago's client mod loader). Adds the corner heights and slopes of cave
ceilings and cave floors to their mouse-over text, and how deep the water is over tiles below the water line,
on the surface and in caves. Cave side walls show the heights along the edge where they meet the open tile.
The tile under the mouse also gets its corner heights and border slopes drawn on it, in the world.

The game already keeps these heights to draw the cave; the mod only shows them.

## Numbers on the tile

With `overlay=true` the tile under the mouse gets its numbers drawn on it: each corner height just inside
that corner (light yellow), each border slope in the middle of that border (light blue). Surface tiles use the
ground, cave floors the floor and cave ceilings the ceiling. A cave side wall gets the floor (yellow) and
ceiling (orange) of its two corners and both slopes in the middle of the edge. Light text with a dark outline.

![A flat grass tile with 11 at its corners and 0 on its borders](screenshots/numbers-on-tile.png)

![Mouse-over text of a cave ceiling above water, with water depth, ceiling corners and heights from the floor](screenshots/water-depth.png)

Hover over a cave ceiling:

```
Ceiling corners : NW 150   NE 152
Ceiling corners : SW 148   SE 150
From floor : NW 30   NE 32
From floor : SW 28   SE 30
Ceiling slopes : N 2   E 2   S 2   W 2      ("flat" when all four are level)
```

Hover over a cave floor:

```
Floor corners : NW 120   NE 120
Floor corners : SW 120   SE 120
To ceiling : NW 30   NE 32
To ceiling : SW 28   SE 30
Floor slopes : flat
```

Hover over a cave side wall (here on the north side of the tile):

```
Wall edge : N side, corners NW / NE
Floor : NW 120   NE 121
Ceiling : NW 150   NE 152
Floor to ceiling : NW 30   NE 31
Edge slopes : floor 1   ceiling 2
```

Hover over a tile below the water line (surface or cave):

```
Water depth : NW 12   NE 8
Water depth : SW 15   SE dry
Deepest : 15
```

| Line | Meaning |
|---|---|
| Ceiling / Floor corners | Height of each corner, in dirt (the units the game uses for slopes) |
| From floor / To ceiling | Ceiling minus floor at that corner |
| Ceiling / Floor slopes | Difference between the two corners of each border (N, E, S, W), like the game's border slopes |
| Water depth | How far each corner is below the water line (0), in dirt; "dry" above it. On the surface also for a tile border (two corners) or tile corner |
| Deepest | The deepest corner of the tile |

North is up on the map, east to the right. The water line is 0 on every Wurm Unlimited map. Only tiles near you have cave height data; further away nothing is added.

| Setting | Default | Meaning |
|---|---|---|
| `enabled` | `true` | The whole mod |
| `show` | `both` | `ceiling`, `floor`, `both` (cave ceilings and cave floors) or `all` (also mine doors and surface tiles) |
| `overlay` | `true` | Draw the corner heights and border slopes on the tile under the mouse (whatever `show` is) |
| `walls` | `true` | Cave side walls: floor, ceiling, floor to ceiling and slopes along the edge they stand on |
| `water` | `true` | Water depth over surface tiles, borders and corners, and over cave floors (whatever `show` is) |
| `floors` | `false` | Built floors and roofs: level, height, height above the ground, ground slopes |
| `bridges` | `false` | Bridge parts: corner heights, slopes, height above the ground |

With `show=all`, a mine door shows the heights of the tile in front of it, and a surface tile shows its
ground corners and slopes.

Console (F1): `caveheights` (shows what is on), `caveheights on|off`, `caveheights show ceiling|floor|both|all`, `caveheights overlay on|off`, `caveheights walls on|off`, `caveheights water on|off`,
`caveheights floors on|off`, `caveheights bridges on|off`. Console changes last until you restart the game.
See [CaveHeightsREADME.txt](CaveHeightsREADME.txt) and [mods/caveheights.properties](mods/caveheights.properties).

Newer versions of Axeblade's Livemap have the same ceiling lines built in. When those are on
(`livemap caveheights on|off`), this mod leaves the ceiling to Livemap, so the lines show once.

It only reads what the client already has; nothing is sent to the server.

**Download:** [CaveHeights-1.5.1.zip](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/CaveHeights-1.5.1/CaveHeights-1.5.1.zip). Copy the zip's `mods` folder into `WurmLauncher` (game closed).
Needs [Ago's client mod loader](https://github.com/ago1024/WurmClientModLauncher).

**Licence:** [MIT](../LICENSE). Use the code in your own mods; just credit all the makers and note that their code is under the MIT licence.
