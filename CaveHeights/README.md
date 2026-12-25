# Cave Heights 1.3.0

> **Beta, for testing.** This mod is on the `beta` branch so others can try it before it goes to `main`.
> Bugs and remarks: Axeblade (axeblade346 on the Sklotopolis forums) or an issue on this repository.

Client mod for Wurm Unlimited (Ago's client mod loader). Adds the corner heights and slopes of cave
ceilings and cave floors to their mouse-over text, and how deep the water is over tiles below the water line,
on the surface and in caves.

The game already keeps these heights to draw the cave; the mod only shows them.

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
| `show` | `both` | `ceiling`, `floor`, `both` (cave ceilings and cave floors) or `all` (also cave walls and surface tiles) |
| `water` | `true` | Water depth over surface tiles, borders and corners, and over cave floors (whatever `show` is) |
| `floors` | `false` | Built floors and roofs: level, height, height above the ground, ground slopes |
| `bridges` | `false` | Bridge parts: corner heights, slopes, height above the ground |

With `show=all`, a cave wall shows the heights of the open tile in front of it, and a surface tile shows its
ground corners and slopes.

Console (F1): `caveheights` (shows what is on), `caveheights on|off`, `caveheights show ceiling|floor|both|all`, `caveheights water on|off`,
`caveheights floors on|off`, `caveheights bridges on|off`. Console changes last until you restart the game.
See [CaveHeightsREADME.txt](CaveHeightsREADME.txt) and [mods/caveheights.properties](mods/caveheights.properties).

Newer versions of Axeblade's Livemap have the same ceiling lines built in. When those are on
(`livemap caveheights on|off`), this mod leaves the ceiling to Livemap, so the lines show once.

It only reads what the client already has; nothing is sent to the server.

**Download (beta):** [downloads/CaveHeights-1.3.0-beta.zip](../downloads/CaveHeights-1.3.0-beta.zip). Copy the zip's `mods` folder into `WurmLauncher` (game closed).
Needs [Ago's client mod loader](https://github.com/ago1024/WurmClientModLauncher).

**Licence:** [MIT](../LICENSE). Use the code in your own mods; just credit all the makers and note that their code is under the MIT licence.
