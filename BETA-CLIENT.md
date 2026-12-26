# Turning on the Wurm Unlimited beta branch

The beta branch is an official version of the game in Steam, last updated in January 2020. It adds two things:

- **Ago's client mod loader is built in.** Mods in `WurmLauncher\mods` load without patching the game.
- **Userpacks.** Every `.jar` in `WurmLauncher\userpacks` can change the game's models, textures and sounds.

This is about the game itself, not the `beta` branch of this GitHub repository, which holds mods that are still being tested.

## Turn it on

1. Close Wurm Unlimited. To be safe, copy your `WurmLauncher\mods` folder somewhere else first.
2. In your Steam library, right-click **Wurm Unlimited** and choose **Properties...**
3. Open **Game Versions & Betas** (called **Betas** in older versions of Steam).
4. Choose **beta_branch**. You don't need an access code.
5. Close the window and let Steam finish the update. If it doesn't start by itself, right-click the game and choose **Update**.

![Steam's Game Versions & Betas page for Wurm Unlimited, with beta_branch chosen](docs/steam-beta-branch.png)

### Afterwards

- **Don't run Ago's patcher (`patcher.bat`) on the beta client.** The loader is already in it, and patching it loads every mod twice, which crashes the game.
- Did you patch the game before you switched? In **Properties > Installed Files**, let Steam verify the game files, so no patched file is left behind.
- Your mods stay in `WurmLauncher\mods`. If any are missing, copy them back.
- Put userpacks in `WurmLauncher\userpacks`. If the folder isn't there, make it.
- The [User Packs](UserPacks) mod isn't needed on the beta client. It does nothing there, so it can stay.

## Go back to the normal version

1. Close the game and open **Game Versions & Betas** again.
2. Choose **Default Public Version** and let Steam finish the update.
3. Install [Ago's client mod loader](https://github.com/ago1024/WurmClientModLauncher/releases) again and run its `patcher.bat`. The normal version has no loader built in, so mods don't load without it.
4. To keep using userpacks, install the [User Packs](UserPacks) mod.

## Sources

[Wurm Unlimited beta 1.9.2.7](https://forum.wurmonline.com/index.php?/topic/173265-wurm-unlimited-beta-1927/) (the game's own announcement) and
[Beta branch and User packs](https://sklotopolis.freeforums.net/thread/7785/beta-branch-user-packs) (Axeblade, Sklotopolis forums).
