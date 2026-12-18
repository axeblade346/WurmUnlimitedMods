# Cave Heights

> **Beta, for testing.** This mod is on the `beta` branch so others can try it before it goes to `main`.
> Bugs and remarks: Axeblade (axeblade346 on the Sklotopolis forums) or an issue on this repository.

Client mod for Wurm Unlimited (Ago's client mod loader). Adds the corner heights and slopes of a cave
ceiling to its mouse-over text, and (since 1.1.0) the level and height of built floors, roofs and bridges
and how high they are above the ground under them.

Cave ceilings have no tile corners or borders to pick, so the game never shows their heights or slopes.
Floors show no height at all, and the tile under a floor can't be picked. The game already keeps these
heights to draw the world; the mod only shows them.

Hover over a cave ceiling:

```
Ceiling corners : NW 150   NE 152
Ceiling corners : SW 148   SE 150
From floor : NW 30   NE 32
From floor : SW 28   SE 30
Ceiling slopes : N 2   E 2   S 2   W 2      ("flat" when all four are level)
```

Hover over a floor (house floors, stairs, ramps, also floors in caves; roofs show the same with "Roof"):

```
Floor level : 2   (60 over NW corner)
Floor height : 1294
Above ground : NW 60   NE 58
Above ground : SW 63   SE 61
Ground slopes : N 2   E 3   S 2   W 3
```

Hover over a bridge part:

```
Bridge corners : NW 1240   NE 1240
Bridge corners : SW 1246   SE 1246
Bridge slopes : N 0   E 6   S 0   W 6
Above ground : NW 85   NE 87
Above ground : SW 120   SE 118
```

| Line | Meaning |
|---|---|
| Ceiling corners | Height of each ceiling corner, in dirt (the units the game uses for slopes) |
| From floor | Ceiling minus cave floor at that corner |
| Ceiling slopes | Difference between the two corners of each border (N, E, S, W), like the game's border slopes |
| Floor / Roof level | Height over the tile's NW corner divided by 30 (one storey), as the server counts it; 0 is the ground floor |
| Floor / Roof height | NW ground corner plus that offset: the floor is flat at this height |
| Above ground | Floor (or bridge) height minus the ground or cave floor at each corner |
| Ground slopes | Slopes of the tile under the floor |
| Bridge corners / slopes | Height of each corner of a bridge part, which can slope |

All heights are in dirt (0.1 m). North is up on the map, east to the right. For stairs and ramps the
numbers are for the bottom; for roofs, where the roof sits on the walls. Cave floors are left as they are:
the game already shows their corners and slopes. Only tiles near you have height data; further away the
height lines are left out.

Console (F1): `caveheights` (shows what is on), `caveheights on|off` (the whole mod),
`caveheights floors on|off` (floors and roofs), `caveheights bridges on|off`.
Settings `enabled`, `floors`, `bridges` in [mods/caveheights.properties](mods/caveheights.properties).
See [CaveHeightsREADME.txt](CaveHeightsREADME.txt).

It only reads what the client already has; nothing is sent to the server.

**Download (beta 1.1.0):** [downloads/CaveHeights-1.1.0-beta.zip](../downloads/CaveHeights-1.1.0-beta.zip). The last stable version (1.0.1) is on the [Releases](https://github.com/axeblade346/WurmUnlimitedMods/releases) page.
