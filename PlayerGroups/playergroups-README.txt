Player Groups 1.4.1 - by Axeblade (axeblade346 on the Sklotopolis forums)

See who is who: a player's main characters and alts in matching colours, and staff ranks as tags. Client side
only: your lists stay on your computer and nothing is sent to the server. Needs BML Style (mods\bmlstyle).

What it does
  - Groups: one or more mains and their alts. Mains get one colour, alts a lighter one, in chat, in the Local (and
    other) player lists and in server windows (each can be switched off).
  - Rank tags such as [GM] or [CA] before names, from the public staff list on the Sklotopolis forums.
  - [TP] tags for trusted players you list yourself (normal players, not staff).
  - Event mode for staff: a timed tag for 2 hours (or a 10 minute test) that is kept when you log in again.
    The rank tags are bright teal while it is on (eventColour in the settings).

Use
  Main menu > Player groups opens the window (console: playergroups). It starts closed.
  Right-click a name in chat: add as main, add as alt of ..., remove, open.
  The window warns when a name is already in another group. Text from /alts can be pasted or put as a .txt file in
  mods\playergroups\import; Steam IDs and profile links are never kept.
  Console (F1): playergroups | playergroups import | playergroups reload

Files in mods\playergroups (made when needed)
  groups.txt : your groups, one line per person:  Main1, Main2 = MAINHEX, ALTHEX : Alt1, Alt2
    (groups-example.txt shows how; a groups.txt from BML Style 1.2 or older is copied over the first time)
  staff-roster.txt : the staff list. It is not in the zip: the mod reads it from the public forum post when the game
    starts and with the refresh button. When the forum can't be read, the list you have is kept.
  trusted.txt : your own trusted players, one name per line (optional).
Settings: mods\playergroups.properties.

Install: close the game, copy the mods folder of the zip into WurmLauncher, and BML Style as well.
Update: keep your own groups.txt, trusted.txt and playergroups.properties.

Changes
  1.4.1 : event mode tags are bright teal instead of dark red, which was hard to read; new setting eventColour.
  1.4 : tags are before the brackets of a sender ([CA]<Name>); senderOnlyNames for names that are also normal words.
  1.3 : one row per group in the window.
  1.2 : [TP] tags for trusted players.
  1.1 : main menu entry, and right-click menu on names in chat.
  1.0 : split off from BML Style.

Licence: MIT. You may use the code in your own mods: credit all the makers and say their code is under the MIT
licence (keep the licence text with it). Code: https://github.com/axeblade346/WurmUnlimitedMods
