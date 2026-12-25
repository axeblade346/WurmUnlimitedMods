Player Launcher 1.0.0 by Axeblade (axeblade346)
===============================================
Starts several of your Wurm Unlimited characters one after the other, each with its own mods, and logs them in.
It is a set of Windows .bat files with one PowerShell script, not a mod.

YOU NEED
1. Ago's client mod loader : https://github.com/ago1024/WurmClientModLauncher
2. Mod Manager by Spike    : https://sklotopolis.freeforums.net/thread/8221/mod-manager
3. Mod Profiles 2.0 or newer by Axeblade : https://github.com/axeblade346/WurmUnlimitedMods/tree/main/ModProfiles
Mod Profiles is a must : it picks the character and connects, and it keeps the mods of each character. Without it the
launcher only tells you what is missing and starts nothing. Steam has to be running.
Mod Profiles 2.0 has an older copy of these files in its zip. Copy these over them.

SET UP
1. Close the game and unzip everything into the WurmLauncher folder, next to WurmLauncher.exe.
2. Log in once with every character you want to use, so the game knows it. Pick each one in the game's launcher once
   and set its mods with the Mod Manager button.
3. Double-click Launch_Players_Setup.bat. It lists the characters found on your PC : type the numbers of the ones to
   start, then the server. Run it again whenever you want other characters or another server.

USE
Double-click Launch_Players.bat and leave its window open until it says that everything is back as it was.
For each character it puts that character's mods in place, starts the game and logs in, waits until the game has
loaded, and starts the next one. At the end your mod files and LaunchConfig.ini are put back as they were.
With SkloGraphics it also uses each character's own SkloGraphics settings and waits while SkloGraphics updates itself.

RECOVER
If the window was closed or the PC restarted halfway, the tidying up at the end was skipped. The game's launcher may then
log in the last character by itself every time you start it. Double-click Launch_Players_Recover.bat. It shows which
characters were started and which were not, and asks :
  C  Continue : start the ones that were not started yet, then tidy up as usual
  K  Clean up and keep the mods as they are now
  U  Undo : put the mods, their settings and LaunchConfig.ini back to how they were before that run
  Q  Quit and change nothing
Launch_Players.bat asks the same when it finds an unfinished run.

THE LIST : Launch_Players.txt
Setup makes this file and you never have to open it, but you can edit it in Notepad :
  server = 192.0.2.10                      the server for everyone
  port = 3724
  first_wait = 60                          seconds to wait after the first character
  wait = 40                                seconds to wait after each of the others
  MyMain                                   starts on the server above
  MyAlt ; 192.0.2.20 ; 3724 ; password     its own server, port and server password
  # MyOther                                a # in front : not started
Make the waits longer if a character starts with the wrong mods on a slow PC.
A server password in this file is plain text, and is in LaunchConfig.ini too while that game starts. Leave it out if you
share the file. The password of your Steam or Wurm account is never asked for or used.

FILES
Launch_Players.bat, Launch_Players_Setup.bat, Launch_Players_Recover.bat   what you double-click
launch_players.ps1                                                         the script they all run
To remove it, delete these four files and Launch_Players.txt. If a run was cut off, run Recover first.

CREDITS
Player Launcher and Mod Profiles : Axeblade (axeblade346)
Mod Manager : Spike. SkloGraphics : Dominikk. Client mod loader : Ago. None of their code is included.

CHANGES
1.0.0  First version on its own. Before this it was only part of Mod Profiles. New : Launch_Players_Setup.bat, and clear
       messages when Mod Profiles or Mod Manager is missing.

Licence: MIT. You may use the code in your own mods: credit all the makers and say their code is under the MIT
licence (keep the licence text with it). Code: https://github.com/axeblade346/WurmUnlimitedMods
