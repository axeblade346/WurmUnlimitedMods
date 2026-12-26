# Player Launcher 1.0.0

Starts several of your Wurm Unlimited characters one after the other, each with its own mods, and logs them in.
Windows `.bat` files with one PowerShell script; not a mod.

> **Needs [Mod Profiles](../ModProfiles) 2.0 or newer**, which picks the character and connects. Mod Profiles needs
> [Mod Manager by Spike](https://sklotopolis.freeforums.net/thread/8221/mod-manager) and
> [Ago's client mod loader](https://github.com/ago1024/WurmClientModLauncher). None of these are in the zip.

## Set up

1. Close the game and unzip everything into `WurmLauncher`, next to `WurmLauncher.exe`. Mod Profiles 2.0 has an older copy
   of these files: copy these over them. 2.1 already has these.
2. Log in once with every character you want to use, and set its mods with the Mod Manager button in the game's launcher.
3. Double-click `Launch_Players_Setup.bat`: pick your characters by number and give the server. No files to edit.

## Use

| Double-click | What it does |
|---|---|
| `Launch_Players.bat` | Starts the characters you picked, one after the other. Leave its window open until it says everything is back as it was |
| `Launch_Players_Setup.bat` | Choose which characters to start, and on which server. Run it again to change them |
| `Launch_Players_Recover.bat` | For a run that was cut off (window closed, PC restarted): continue it, clean up, or undo it. Without this the game's launcher may keep logging in the last character by itself |

Waiting times, and another server or a server password per character: see [Launch_Players-README.txt](Launch_Players-README.txt).

## Download

[PlayerLauncher-1.0.0.zip](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/PlayerLauncher-1.0.0/PlayerLauncher-1.0.0.zip)

## Credits

Axeblade (Player Launcher and Mod Profiles), Spike (Mod Manager), Dominikk (SkloGraphics), Ago (client mod loader).
None of the others' code is included.

**Licence:** [MIT](../LICENSE). Use the code in your own mods; just credit all the makers and note that their code is under the MIT licence.
