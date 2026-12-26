# Mod Profiles 2.1 (add-on to Mod Manager by Spike)

> **Needs [Mod Manager by Spike](https://sklotopolis.freeforums.net/thread/8221/mod-manager) (Sklotopolis forums).** Install that first: without it the game will not start.
> It is not included here; get it from Spike's post.

> **2.1 is not tested in the game yet.** Please report what you see: Axeblade (axeblade346 on the Sklotopolis forums) or an issue
> on this repository. [2.0](https://github.com/axeblade346/WurmUnlimitedMods/releases/tag/ModProfiles-2.0) stays available.

Client mod for Wurm Unlimited: every character gets its own set of mods. Pick a player in the launcher and that player's
mods are switched on and off, userpacks can be on or off per player, and each player can have its own SkloGraphics
settings. It can also copy window layouts from one player to others, and `Launch_Players.bat` starts several players one
after the other.

The **Mod Manager** button in the launcher opens the window:

![The Wurm Unlimited launcher with the Mod Manager button at the bottom right](screenshots/launcher.png)

Spike's mod list is on the left, and Mod Profiles adds the two parts next to it: the chosen player's settings, and copying
window layouts to other players. The names in the pictures are made up, and your list shows your own mods.

![The Mod Manager window with the Mod Profiles settings and window layout parts](screenshots/window.png)

New in 2.1:

- All new settings of a SkloGraphics update reach every player's copy, with that player's own choices kept. 2.0 missed the ones
  that are switched off by default (`#name=value`).
- Damaged or missing copies of a player's settings are repaired.
- The launcher script is the newer one from [Player Launcher](../PlayerLauncher) 1.0.0. Run `Launch_Players_Setup.bat` to pick your
  characters by number.

Made with Spike's permission. The Mod Manager button and window, "Add Mod (.zip)", switching mods and restarting the
launcher are Spike's; Mod Profiles adds its own part to that window. None of Spike's code is included, and everything in
the code that works with Spike's mod is in `SpikeAddon.java`, marked `[Spike]`.

Full description: [ModProfiles-README.txt](ModProfiles-README.txt).

**Download:** [ModProfiles-2.1.zip](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/ModProfiles-2.1/ModProfiles-2.1.zip). Close the game, then copy everything in the zip into `WurmLauncher`.
Needs [Ago's client mod loader](https://github.com/ago1024/WurmClientModLauncher) and [Mod Manager by Spike](https://sklotopolis.freeforums.net/thread/8221/mod-manager).

**Licence:** [MIT](../LICENSE). Use the code in your own mods; just credit all the makers and note that their code is under the MIT licence.
