# Cave Heights

Client mod for Wurm Unlimited (Ago's client mod loader). Adds the corner heights and slopes of a cave
ceiling to its mouse-over text.

Cave ceilings have no tile corners or borders to pick, so the game never shows their heights or slopes.
It already keeps these heights to draw the cave; the mod only shows them.

Hover over a cave ceiling:

```
Ceiling corners : NW 150   NE 152
Ceiling corners : SW 148   SE 150
From floor : NW 30   NE 32
From floor : SW 28   SE 30
Ceiling slopes : N 2   E 2   S 2   W 2      ("flat" when all four are level)
```

| Line | Meaning |
|---|---|
| Ceiling corners | Height of each ceiling corner, in dirt (the units the game uses for slopes) |
| From floor | Ceiling minus floor at that corner |
| Ceiling slopes | Difference between the two corners of each border (N, E, S, W), like the game's border slopes |

North is up on the map, east to the right. Cave floors are left as they are: the game already shows
their corners and slopes. Only tiles near you have height data; further away nothing is added.

Console (F1): `caveheights` (shows whether it's on), `caveheights on|off`.
See [CaveHeightsREADME.txt](CaveHeightsREADME.txt) and [mods/caveheights.properties](mods/caveheights.properties).

It only reads what the client already has; nothing is sent to the server.

**Download:** the `CaveHeights` zip on the [Releases](https://github.com/axeblade346/WurmUnlimitedMods/releases) page.
