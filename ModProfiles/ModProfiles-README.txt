Mod Profiles 2.1 - an add-on to Mod Manager by Spike: per player mods, userpacks on/off and SkloGraphics settings;
window layouts copied between players; Launch_Players.bat, for Wurm Unlimited
==========================================================================================

Mod Profiles needs "Mod Manager" by Spike (also known as KillerSpike):
  https://sklotopolis.freeforums.net/thread/8221/mod-manager
Made with Spike's permission. What comes from his mod and what Mod Profiles adds:
  Spike's Mod Manager:  the "Mod Manager" button at the top of the launcher, the Mod Manager window with the
                        list of mods and their tick boxes, "Add Mod (.zip)", Save / Cancel, switching mods on
                        and off, and restarting the launcher.
  Mod Profiles adds:    the "Mod Profiles by Axeblade" part of that window (mods kept per player, userpacks,
                        SkloGraphics settings) and "Mod Profiles: window layout"; switching to a player's mods
                        when the player is picked; Launch_Players.bat and the auto login.
In the code, everything that uses Spike's mod is in SpikeAddon.java and marked [Spike].
Please contact Axeblade for any bugs with Mod Profiles:
  axeblade346 on the Sklotopolis forums
  axeblade on the Wurm modding discord.

Install
  1. Install Mod Manager by Spike first (WurmLauncher\mods\ModManagerMod.properties and
     WurmLauncher\mods\ModManagerMod\ModManagerMod.jar). Without it the game will not start, because
     Mod Profiles asks the mod loader for it (depend.requires=ModManagerMod).
  2. Copy everything in the zip into WurmLauncher (next to WurmLauncher.exe):
    WurmLauncher\mods\modprofiles.properties
    WurmLauncher\mods\modprofiles\modprofiles.jar
    WurmLauncher\mods\ModProfiles-README.txt (this file)
    WurmLauncher\Launch_Players.bat, Launch_Players_Recover.bat, launch_players.ps1
  Launch_Players.txt is made by the mod the first time the game starts (see below).
  Needs Ago's client mod loader and Spike's Mod Manager. The "launcher" mod is NOT needed.

Mods per player
  * Pick a player in the launcher's Name box. The first time, that player keeps the mods as they are now
    and they are saved as the player's profile.
  * Press Spike's "Mod Manager" button (top of the launcher). His list shows the mods; tick what this player
    uses. The "Mod Profiles by Axeblade" part next to it shows the player, "Use the packs in
    WurmLauncher\userpacks" and the SkloGraphics settings. Save keeps it all for the player picked.
  * Mod Manager and Mod Profiles are always on, so they are left out of the list (switching either off would
    stop the game from starting).
  * Userpacks off for a player: the game starts without any of the packs in userpacks for that
    player. Userpacks are read when Connect is pressed, so this needs no restart. (Userpacks are
    a feature of the beta branch of the game; on the normal branch the box does nothing.)
  * Pick another player: that player's mods are switched on/off (with Mod Manager's own switching). Mods are
    loaded when the game starts, so if the set differs from the one loaded now the launcher asks to restart
    (Mod Manager's own restart), and picks the same player again after the restart.
  * New mods you install (also with "Add Mod (.zip)") are added to every profile as they are (on/off) the
    first time.
  * The launcher's server list shows each server's address in front of its name
    (e.g. "185.43.10.45:3724 - Bora Bora"), for Launch_Players.txt.

SkloGraphics settings per player (only when SkloGraphics is installed)
  * Each player has an own copy of mods\skloGraphics.properties:
        mods\modprofiles\players\<player>.skloGraphics.properties
    made from the current file the first time the player is picked. When a player is picked (or
    started by Launch_Players.bat) that copy is put in place, so SkloGraphics starts with it.
  * "Edit skloGraphics settings for <player>..." in the Mod Manager window opens the copy in Notepad.
    Save it, then press Save in the Mod Manager window.
  * Changing mods\skloGraphics.properties itself (by hand or in game) is kept for the player
    that was picked at the time.
  * After a SkloGraphics update every player's copy gets the new settings, with that player's own
    choices kept (old copies kept as .bak), and the Mod Manager window shows what changed. Check the
    settings, then press "Settings checked".
    SkloGraphics' own updater only adds settings that are switched on in the new version, not the ones
    shipped as "#name=value". Mod Profiles keeps the new version's settings file when the game closes for
    the update (mods\modprofiles\release) and adds the rest from it.
    A zip unpacked over the old files works too: your choices are put back into the new file.
  * Every game start checks all copies: one that misses settings is brought up to date, and one that is
    damaged or gone is made again from its .bak (a damaged file is kept as .damaged).
  * If the new version's settings file can't be found, the Mod Manager window says so and where to put it.
    Until then Launch_Players.bat stops before starting anyone, and it also stops between
    players if SkloGraphics updates itself during the run.
  * SkloGraphics updates itself by closing the game, swapping SkloGraphics.jar and starting the
    game again. Windows can't swap the jar while ANY Wurm client has it open, so:
      - Launch_Players.bat waits after each player while an update is being installed
        (a newer SkloGraphics.jar is waiting in mods\skloGraphics\update\staging), and only then starts the next;
      - it refuses to start when an update is waiting and a Wurm client is already open.
    If the game keeps restarting with "the game did not release SkloGraphics.jar in time" in
    mods\skloGraphics\update\helper.log: close every Wurm client (check Task Manager for
    WurmLauncher) and start one; the update then installs.
  * Without SkloGraphics in the mods folder none of this is done.

Window layout (right side of the Mod Manager window, "Mod Profiles: window layout")
  * Pick the main player, tick the players to copy to, press "Copy window layout".
  * Copies every windows_<screen size>.txt of the main player (e.g. windows_1920x1017.txt in
    PlayerFiles\players\YourCharacter): position, size and state of each window.
  * Named windows (inventory, chat, skills, compass, ...) are copied. The numbered ones are opened
    containers (the number is the item's id, so it differs per player): they are only copied when
    "Also container windows" is ticked; otherwise each player keeps their own.
  * Each player's old file is kept as windows_<screen size>.txt.bak.
  * Close the games of the players you copy to first: a game writes its own layout when it closes.

Where it saves
  WurmLauncher\Launch_Players.txt
      The players for Launch_Players.bat: made on the first start, new players added (with a # in
      front) on later starts. Your own changes are kept.
  WurmLauncher\mods\modprofiles\players\<player>.properties
      One file per player, made the first time the player is picked in the launcher. Plain text,
      one line per mod (you can edit it in Notepad; it is read the next time the player is picked
      or started by Launch_Players.bat):
          skloGraphics=true        on
          livemap=false            off
          @userpacks=true          use WurmLauncher\userpacks for this player
      Updated when you press Save in the Mod Manager window, or when the mod files are switched another
      way (by hand, or another mod manager) while that player is picked.
  WurmLauncher\mods\modprofiles\players\<player>.skloGraphics.properties
      That player's SkloGraphics settings (.bak: before the last SkloGraphics update).
  WurmLauncher\mods\modprofiles\settings_state.properties, base\skloGraphics.properties
      The SkloGraphics settings file as last seen, to notice updates. No need to edit them.
  WurmLauncher\mods\modprofiles\release
      The settings file of each SkloGraphics version as it was shipped, and applied.properties: which version
      each player's copy was brought up to date with. No need to edit them.
  WurmLauncher\mods\modprofiles\skloGraphics_update.txt
      Only there after a SkloGraphics update, until "Settings checked" is pressed.
  WurmLauncher\mods\modprofiles\state.properties
      How the mod files were last set and for which player, so changes made outside Mod Profiles
      are noticed. No need to edit it.
  WurmLauncher\mods\modprofiles\next_player.txt
      Only there for a moment while the launcher restarts, so it picks the same player again.
  WurmLauncher\PlayerFiles\players\<player>\windows_<screen size>.txt.bak
      The player's window layout from before the last "Copy window layout".
  WurmLauncher\LaunchConfig.ini.launchplayers
      Only there while Launch_Players.bat runs: the original LaunchConfig.ini, put back at the end.
  WurmLauncher\mods\modprofiles\launch_run.txt, launch_start.properties, *.launchplayers
      Only there while Launch_Players.bat runs: which players are started so far, and the mods and
      settings from before the run. Launch_Players_Recover.bat uses them after a run that was cut off.

Launch_Players.bat - start several players one after the other
  1. Pick each player in the launcher once, so each has a mod profile.
  2. Launch_Players.txt (next to WurmLauncher.exe) is made by Mod Profiles the first time the game
     starts, with every player in WurmLauncher\PlayerFiles listed with a # in front. Players
     made later are added the same way the next time the game starts; your own lines are kept.
     Remove the # in front of the players to start, and set the server, e.g.
         server = 176.9.149.249
         port = 3724
         YourCharacter
         YourAlt ; 176.9.149.249 ; 3724
     (Mod Profiles shows each server's address and port in front of its name in the launcher.)
  3. Double-click Launch_Players.bat. For each player it puts that player's mods in place,
     starts the game, and the game picks the player and connects by itself (through the
     launcher's own Connect, so logs, Steam and other mods work as normal). It waits
     "first_wait" seconds (60) after the first player - mods such as SkloGraphics may update
     themselves then - and "wait" seconds (40) after each of the others, for each game to load its
     mods before the next one starts.
  4. At the end LaunchConfig.ini and the mod files are put back as they were. (If it is cut off,
     the next run puts LaunchConfig.ini back from LaunchConfig.ini.launchplayers.)
  Steam has to be running. Raise "wait" / "first_wait" if a game starts with the wrong mods on a slow PC.

Launch_Players_Recover.bat - after a run that was cut off
  If the Launch_Players window is closed (or the PC restarts) while it runs, it can't tidy up: a player
  may stay in LaunchConfig.ini (WurmLauncher.exe then logs that player in every time), and backup files
  stay in the mods\modprofiles folder. Double-click Launch_Players_Recover.bat. It lists what was left
  behind, which players were started and which were not, and asks:
      C  Continue: start the players not started yet, then tidy up as usual
      K  Clean up and keep the mods as they are now (the left-over files are deleted)
      U  Undo: put the mods, their settings and LaunchConfig.ini back to how they were before that run
      Q  Quit and leave everything as it is
  Launch_Players.bat asks the same when it finds such files, so you never have to delete them by hand.

This does not use the "launcher" mod's own auto login (-DpatchStart), which skips the launcher's
start-up code. The "launcher" mod is not needed.

Mod Profiles 2.1 (25 Dec 2026): all new settings of a SkloGraphics update reach every player's copy, also the
ones shipped as "#name=value" (2.0 missed those); damaged or missing copies are repaired; no restart is asked
for when only such lines were added.

Mod Profiles 2.0 (19 Dec 2026): now an add-on to Spike's Mod Manager. Mod Profiles' own "Mods" button,
mods window, switching and restart are gone; it uses Spike's button, window, switching and restart.
Launch_Players_Recover.bat added.

Licence: MIT. You may use the code in your own mods: credit all the makers and say their code is under the MIT
licence (keep the licence text with it). Code: https://github.com/axeblade346/WurmUnlimitedMods
