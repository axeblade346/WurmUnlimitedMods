Assisted Continue Crafting ( V#: 1.4.1 ) by Axeblade
===================================================

Fills the crafting window's empty slot with the next component an unfinished item needs, so you only have to
click Continue. Only use it where the server owner allows it.

Install : copy the mods folder from the zip into your WurmLauncher folder, so you get
mods\assistedcrafting.properties and mods\assistedcrafting\assistedcrafting.jar. Restart the game.

How it works
- Open the crafting window and put an unfinished item in one slot. Leave the other slot empty.
  The unfinished item can be in your inventory or on the ground, like an unfinished guard tower, forge or knarr
  (Continue building / drag it into the window). Planned fences, walls, floors and roofs are left to you.
- Every 5 seconds (changeable, 3 at least) it looks at what the unfinished item still needs (the list the game shows in the window)
  and puts the first needed component from your inventory into the empty slot: all you have of it, up to 100,
  never more than it still needs. It uses the game's own "add to crafting window" keybind path.
  Optional parts are left to you.
- You click Continue, as often as you like and your action queue allows.
- When the slot is used up it fills it again, until the item needs no more of that component, then it does the
  next one. Anything needed more than 100 times (a guard tower's 500 clay) is filled 100 at a time,
  so you don't have to carry it all at once.
- It takes from your root inventory first, then the containers in it, then the containers inside those.
- Rare, supreme and fantastic items are left alone unless you turn them on (assist rare on). Then they are
  added last: it keeps room for them, so it adds normal ones only up to what is needed minus your rarity ones,
  and the rarity ones go in at the end. Rarity is read from the item itself, so plain "rare meat" counts as normal.
- Leave the last one to you (assist leave peg): it adds what is needed minus 1, and when only 1 is left it moves
  on to the next component. Handy for a knarr, where the last wood piece added sets the ship's wood type.
- It writes what it did to the console (F1), not the Event tab. When you have none, the console says so once.

What it does NOT do
- It never clicks Continue or Create, never starts, repeats or queues an action.
- It never replaces an item you put in a slot, and does nothing while the window is closed.
- It only takes items from your own inventory (bags in it included): not from other containers or the ground.
  The unfinished item itself may be on the ground.
- It does not move your character.

Console (F1)
- assist : on or off, settings, last error
- assist on | assist off
- assist items <1-100> : most to put in the slot at a time
- assist messages on|off : what it put in the slot shown in the console or not (saved)
- assist every <seconds> : time between checks, 3 at least (5 by default)
- assist rare on|off : also use rare, supreme and fantastic items, added last (off by default; saved)
- assist leave <component> : leave the last one of it to you, e.g. assist leave peg (again to undo; saved)
- assist leave all : the last one of every component; assist leave none : clears the list

1.2.0 : works with unfinished items on the ground too (guard towers, forges, ships).
1.4.1 : the settings window no longer opens by itself at login.
1.4.1 : the settings window no longer opens by itself at login.
1.4.1 : the settings window no longer opens by itself at login.
1.4.1 : the settings window no longer opens by itself at login.
1.4.1 : the settings window no longer opens by itself at login.
1.4.0 : a settings window: Options menu > Assisted crafting (all settings, saved; same as the commands).
1.3.0 : root inventory first, then containers; rarity items (off by default, added last); leave the last one.

Settings window: Options menu (Esc) > "Assisted crafting". Every change there and every command is saved.

Settings in mods\assistedcrafting.properties : enabled, checkSeconds, itemsPerFill, consoleMessages, useRare, leaveOne.

Licence: MIT. You may use the code in your own mods: credit all the makers and say their code is under the MIT
licence (keep the licence text with it). Code: https://github.com/axeblade346/WurmUnlimitedMods

Licence: MIT. You may use the code in your own mods: credit all the makers and say their code is under the MIT
licence (keep the licence text with it). Code: https://github.com/axeblade346/WurmUnlimitedMods

Licence: MIT. You may use the code in your own mods: credit all the makers and say their code is under the MIT
licence (keep the licence text with it). Code: https://github.com/axeblade346/WurmUnlimitedMods

Licence: MIT. You may use the code in your own mods: credit all the makers and say their code is under the MIT
licence (keep the licence text with it). Code: https://github.com/axeblade346/WurmUnlimitedMods

Licence: MIT. You may use the code in your own mods: credit all the makers and say their code is under the MIT
licence (keep the licence text with it). Code: https://github.com/axeblade346/WurmUnlimitedMods
