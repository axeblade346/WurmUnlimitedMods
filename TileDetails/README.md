# Tile Details 2.0.3

Client mod for Wurm Unlimited (Ago's client mod loader). Shows the corner heights and slopes of tiles: in the mouse-over text
of cave ceilings, floors and side walls, drawn on the tile under the mouse, and in road builder mode on the tiles ahead of
you. It also shows how deep the water is. This mod was called **Cave Heights** until version 1.5.1.

> **Coming from Cave Heights? Remove the old mod first.** With the game closed, delete `caveheights.properties` and the
> `caveheights` folder from `WurmLauncher/mods`. Tile Details replaces it, and the two should not run together.

The game already keeps these heights; the mod only shows them.

## Road builder mode

![Road builder mode: heights and slopes on the tiles ahead, with a thin red border round the steep ones](screenshots/road-builder.png)

Type `td road` in the console, or tick it in the window. The heights (yellow) and slopes (blue) are drawn on the tiles ahead of
you: your own row plus 5 rows in front, 5 tiles wide. Ahead is the way you face, rounded to the nearest 45 degrees.

A tile that is too steep for a highway gets a thin red border: any slope over 20, or its highest corner more than 20 above its
lowest. Exactly 20 is fine. You can change the limit, the size of the area and the colours. The borders show on the surface;
in caves you get the numbers only.

## The window

Type `td gui`, or pick Tile Details in the Options menu. It has every switch of the mod, road builder and the text colours. It
starts closed. Changes work at once, and **Save** writes them to `mods/tiledetails.properties`.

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
| `road` | `false` | Road builder mode |
| `roadAhead`, `roadWide` | `5`, `5` | Rows in front of you, and tiles wide |
| `steep`, `steepLimit` | `true`, `20` | Thin border round tiles steeper than the limit, in road builder mode |
| `colourHeight`, `colourSlope`, `colourCeiling`, `colourSteep`, `colourOutline` | | Colours as R,G,B |

With `show=all`, a mine door shows the heights of the tile in front of it, and a surface tile shows its
ground corners and slopes.

Console (F1): `td` (shows what is on), `td on|off`, `td gui`, `td road on|off`, `td steep on|off`, `td limit 20`,
`td show ceiling|floor|both|all`, `td overlay on|off`, `td walls on|off`, `td water on|off`, `td floors on|off`,
`td bridges on|off`, `td save`. `/td ...` in chat works too, and so do the old `caveheights ...` commands. Console changes last until
you restart the game, unless you type `td save`.
See [TileDetailsREADME.txt](TileDetailsREADME.txt) and [mods/tiledetails.properties](mods/tiledetails.properties).

## Coming from Cave Heights

Want to keep your settings? Copy them from `mods/caveheights.properties` into `tiledetails.properties` first. Then delete
`caveheights.properties` and the `caveheights` folder from `mods` (game closed).

Newer versions of Axeblade's Livemap have the same ceiling lines built in. When those are on
(`livemap caveheights on|off`), this mod leaves the ceiling to Livemap, so the lines show once.

It only reads what the client already has; nothing is sent to the server.

**Remove the old Cave Heights mod first** if you have it (see above).

**Download:** [TileDetails-2.0.3.zip](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/TileDetails-2.0.3/TileDetails-2.0.3.zip). Copy the zip's `mods` folder into `WurmLauncher` (game closed).
Needs [Ago's client mod loader](https://github.com/ago1024/WurmClientModLauncher).

Thanks to bdew, whose Scanner showed how to draw the borders so they also show with SkloGraphics, and to encode32 for WurmEsp (MIT).

**Licence:** [MIT](../LICENSE). Use the code in your own mods; just credit all the makers and note that their code is under the MIT licence.
