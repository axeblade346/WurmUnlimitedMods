# Code Names 1.3.1

> **For personal use or testing only.** Not for general use: this mod is on the `personal-testing` branch,
> unfinished or made for one person's own setup. Use it at your own risk.

Client mod for Wurm Unlimited (Ago's client mod loader). Adds the game's code name of whatever is
under the mouse to the hover tooltip. Works with the normal tooltip and with SkloGraphics' hover card.

| Hovering | Shows |
|---|---|
| cave walls | `img.texture.cave.marble`, ore textures |
| ground tiles | `img.texture.terrain.grass`, plus the tree or bush model |
| items | the model name the server sent, e.g. `model.rune.magranon.rift crystal.cherrywood.` |
| creatures, walls, fences, floors, roofs, bridges | their model names |

With `showFiles=true` it also shows the file that was used and the pack it came from, for example
`UP_creatures_Horses.jar:creatures/horse/Horse_main.wom`.

That's what you need to replace one item's model with a userpack: map the full name the server
sends to your own `.wom`. See [CodeNamesREADME.txt](CodeNamesREADME.txt).

Console (F1): `codenames on|off`, `codenames files on|off`, `codenames all on|off` (`cn` for short).

It only shows names the client already has; nothing is sent to the server.

**Download:** [CodeNames-1.3.1-personal.zip](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/CodeNames-1.3.1/CodeNames-1.3.1-personal.zip). Copy the zip's `mods` folder into `WurmLauncher` (game closed).
Needs [Ago's client mod loader](https://github.com/ago1024/WurmClientModLauncher).

**Licence:** [MIT](../LICENSE). Use the code in your own mods; just credit all the makers and note that their code is under the MIT licence.
