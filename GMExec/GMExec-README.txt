GM exec 1.1.1 - by Axeblade

What it does
  Runs the GM "#" lines of a console exec file one at a time, with a pause between them.
  Starting another set while one is running adds it to the end of the queue, with the same pause.
  The game's own "exec" sends every line at once, and the server then only takes the first # command.

Safety
  - Only enable it for your own GM test character (Mod Profiles).
  - Locked until the Event tab shows the home server's welcome message:
      "This is a Test server for Axeblade mods"
    It locks again on every new login or reconnect, so it can't be used on Sklotopolis or any other server.
  - Only lines that start with "#" (or "say #") are sent. Everything else in the file is skipped,
    so it can't run actions, binds or other console commands. # commands do nothing without GM power.

Console
  gmexec               - shows whether it is locked or unlocked
  gmexec <file>        - e.g. gmexec gg-chain.txt (files in PlayerFiles\configs\default, same as exec)
  gmexec stop          - drop the lines still waiting

Settings (mods\gmexec.properties)
  unlockText - the Event message that unlocks it
  delayMs    - pause between lines in milliseconds (at least 400, default 800)

Log
  mods\gmexec\gmexec.log

1.1.1: two lines in the texts reworded, and it now comes with the MIT licence. The mod itself is the same as 1.1.

Licence: MIT. You may use the code in your own mods: credit all the makers and say their code is under the MIT
licence (keep the licence text with it). Code: https://github.com/axeblade346/WurmUnlimitedMods
