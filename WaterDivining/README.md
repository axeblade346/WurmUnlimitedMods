# Water Divining 1.3.4

Client mod for Wurm Unlimited (Ago's client mod loader). Finds the water source for a well from your
pendulum readings.

Use a pendulum as usual. Each answer is read from the Event tab together with the tile you stood on,
and markers are put on the tiles where the water source can be. Take readings inside the marked area
until one tile is left: it gets an unfinished stone well, and the Event tab gives its coordinates and
direction from you.

| Marker | Meaning |
|---|---|
| Green deed flag (arrow) | Can be the water source, fits every reading |
| Yellow deed flag ("perim") | The readings do not all fit one water source (probably more than one nearby); these tiles fit the most readings |
| Red deed flag ("DEED") | Where you took a reading |
| Unfinished stone well | The water source, found (the other markers are taken away then) |

Every marker is put on the surface and on the cave floor below it where the cave is open, and both are
shown together: from a cave you see the surface markers out of the entrance, and from outside the cave
markers through it. A water source counts on both levels and is often near a cave entrance.

![The water source found: an unfinished stone well, the only marker left](screenshots/water-source-found.jpg)

![Red flags where readings were taken, green flags on the possible tiles](screenshots/reading-flags-and-possible-tiles.jpg)

![Markers on a hill and inside a cave entrance](screenshots/markers-at-cave-entrance.jpg)

![A reading spot (red flag) among the possible tiles](screenshots/reading-spot-and-markers.jpg)

## How the pendulum answers

From the server code (`Locates.locateSpring`): it looks for water sources in a square of *range* tiles
around you, takes the one nearest to you in a straight line, and reports its distance as the larger of
the east-west and north-south steps.

| Message | Distance |
|---|---|
| now swings frantically | 0 (your tile) |
| swings rapidly back and forth | 1 |
| is swinging in a circle | 2 |
| is starting to move | 3-4 |
| faint tugs | 5 up to the range: 9 (copper, lead, zinc, tin), 10 (wood, stone, iron and most others), 11 (gold, adamantine), 12 (glimmersteel, seryll) |
| seems dead | not used: no water in range, or a failed roll even with water nearby |

The mod uses the tile you stand on, as the server counts it. Positions shown with one decimal (like the
compass mouse-over) can be rounded up to the next tile.

## Console (F1)

`divine`, `divine list` (readings and every possible tile, to copy), `divine undo`, `divine reset`
(or `divine clear`), `divine range <9-12>`, `divine show on|off`, `divine test`, `divine debug`.

Readings and markers clear themselves 15 minutes after the last reading (`clearAfterMinutes`).
See [WaterDiviningREADME.txt](WaterDiviningREADME.txt) and [mods/divining.properties](mods/divining.properties).

The mod only reads messages and your position. The markers exist only in your client, added the way
the server adds its own items; nothing is sent to the server, and your character is never moved.

## Credits

The Wurmpedia "Water divining" page for the pendulum messages, and bdew's
[compass](https://github.com/bdew-wurm/compass) mod for the coordinates. No code was taken from them; the
distances come from the game's own server code.

**Download:** [WaterDivining-1.3.4.zip](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/WaterDivining-1.3.4/WaterDivining-1.3.4.zip). Copy the zip's `mods` folder into `WurmLauncher` (game closed).
Needs [Ago's client mod loader](https://github.com/ago1024/WurmClientModLauncher).

**Licence:** [MIT](../LICENSE). Use the code in your own mods; just credit all the makers and note that their code is under the MIT licence.
