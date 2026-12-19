# Cave Heights

> **Beta, for testing.** This mod is on the `beta` branch so others can try it before it goes to `main`.
> Bugs and remarks: Axeblade (axeblade346 on the Sklotopolis forums) or an issue on this repository.

Client mod for Wurm Unlimited (Ago's client mod loader). Adds the corner heights and slopes of cave
ceilings and cave floors to their mouse-over text.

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

| Line | Meaning |
|---|---|
| Ceiling / Floor corners | Height of each corner, in dirt (the units the game uses for slopes) |
| From floor / To ceiling | Ceiling minus floor at that corner |
| Ceiling / Floor slopes | Difference between the two corners of each border (N, E, S, W), like the game's border slopes |

North is up on the map, east to the right. Only tiles near you have cave height data; further away nothing is added.

| Setting | Default | Meaning |
|---|---|---|
| `enabled` | `true` | The whole mod |
| `show` | `both` | `ceiling`, `floor`, `both` (cave ceilings and cave floors) or `all` (also cave walls and surface tiles) |
| `floors` | `false` | Built floors and roofs: level, height, height above the ground, ground slopes |
| `bridges` | `false` | Bridge parts: corner heights, slopes, height above the ground |

With `show=all`, a cave wall shows the heights of the open tile in front of it, and a surface tile shows its
ground corners and slopes.

Console (F1): `caveheights` (shows what is on), `caveheights on|off`, `caveheights show ceiling|floor|both|all`,
`caveheights floors on|off`, `caveheights bridges on|off`. Console changes last until you restart the game.
See [CaveHeightsREADME.txt](CaveHeightsREADME.txt) and [mods/caveheights.properties](mods/caveheights.properties).

Newer versions of Axeblade's Livemap have the same ceiling lines built in. When those are on
(`livemap caveheights on|off`), this mod leaves the ceiling to Livemap, so the lines show once.

It only reads what the client already has; nothing is sent to the server.

**Download (beta 1.2.0):** [downloads/CaveHeights-1.2.0-beta.zip](../downloads/CaveHeights-1.2.0-beta.zip). The last stable version (1.0.1) is on the [Releases](https://github.com/axeblade346/WurmUnlimitedMods/releases) page.
