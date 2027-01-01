# Sklo Planters 0.4 (mod) and 0.3 (userpack)

> Mod version: **FOR TESTING, USES UNLIMITED MODELS ONLY**. The models and textures come from Wurm Unlimited itself, nothing from Wurm Online.
>
> **The mod version 0.4 is tested in the game.** The userpack 0.3 is not tested in the game yet. Please report what you see:
> Axeblade (axeblade346 on the Sklotopolis forums) or an issue on this repository.

Planter models for [Sklotopolis](https://sklotopolis.com): pottery planters holding nettles, woad, cocoa beans or any of the
six mushrooms show a pot with that plant instead of a sack or "?". It has a model for each of the 9 plants.

![The 9 planters](SkloPlanters-all9-preview.png)

A yellow mushroom planter in the game (taken with 0.2; the models are the same):

![A pottery planter with yellow mushrooms in the game](screenshots/yellow-mushroom.png)

## Planter icons (new in 0.4, mod only)

A planted pottery planter in your inventory, a container or a planter rack shows the icon of what grows in it, instead of the
empty planter icon. This works for every plant, also the game's own herbs and spices.

![An inventory list in which each planter has the icon of its plant](screenshots/planter-icons.png)

Planters standing on the ground keep the planter icon, because the server doesn't send the plant's name there. To turn the icons
off, set `planterIcons=false` in `mods/skloplantersmod.properties`.

## Models

The models and textures are the game's own basil pot and plants, put together. Those belong to Code Club AB, so the MIT licence
can't cover them: it covers only the scripts, settings and mappings file.

How it works: [Pottery-Planters-Plan.md](Pottery-Planters-Plan.md). Rebuilding the models: [README.txt](README.txt), with
[build_planters.py](build_planters.py), [planters.json](planters.json) and the [WOM-Converter](../WOM-Converter).

## Download

Pick **one** of the two. They show the same plants, but only the mod has the planter icons.

| Form | Download | Install (game closed) | Needs |
|---|---|---|---|
| Mod 0.4: **FOR TESTING, USES UNLIMITED MODELS ONLY** | [SkloPlantersMod-0.4.zip](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/SkloPlantersMod-0.4/SkloPlantersMod-0.4.zip) | Copy the zip's `mods` folder into `WurmLauncher` | [Ago's client mod loader](https://github.com/ago1024/WurmClientModLauncher) (built into the beta client) |
| Userpack 0.3 | [SkloPlanters-0.3.zip](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/SkloPlanters-0.3/SkloPlanters-0.3.zip) | Copy the zip's `userpacks` folder into `WurmLauncher` | The [beta client](../BETA-CLIENT.md), or the [UserPacks](../UserPacks) mod on the normal client |

**Coming from 0.2?** The new userpack replaces `userpacks/SkloPlanters.jar`. If you choose the mod, delete that file.

New in 0.3: the mod form, and the textures are inside, so the Server Packs mod is no longer needed (0.2 only worked with it).
The mod's code is in [mod](mod).

**Licence:** [MIT](../LICENSE) for Axeblade's scripts, settings and mappings; the models and textures are Code Club AB's (see above).
Credit all the makers when you use it.
