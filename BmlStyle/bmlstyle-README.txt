BML Style 1.6.1 - by Axeblade (axeblade346 on the Sklotopolis forums)

Servers send many of their windows as BML (deed forms, questions, mod windows). BML Style gives them a better
look, client side only, and is a shared base other mods can hook into. Sermon Style and Player Groups need it.

For players
  - buttons drawn with the main menu button face of your GUI skin; buttons you cannot press get a red face
    and grey text, so it is clear they are off (colours in bmlstyle.properties)
  - links in a window get an "Open <site>" button (your own browser), and "type /voted ..." style lines a
    "Send /voted" button; both are handled on your computer only and are sent nowhere until you click
  - log in, log out and lost link lines in chat in their own colours
  - no more black chat text: pieces the game would draw in black are drawn white
  - SkloGraphics :emoji: codes keep showing as pictures; a line with an emoji in it stays one colour
  - your own font for server windows (optional)
  - windows you want left alone: skipTitles=
  Settings: mods\bmlstyle.properties. After a change, type  bmlstyle reload  in the console (F1).
  Text, buttons and their places stay as the server sends them; the server gets the same answers.

Install: close the game, copy the mods folder of the zip into WurmLauncher.
Uninstall: delete bmlstyle.properties and the bmlstyle folder (and mods that need it: Sermon Style, Player Groups).

Optional mods that build on it
  Player Groups : colours for players and their alts, and rank tags.
  Sermon Style : an easier to read sermon tracker and Sermon tab.
  One zip has all three.

For mod makers: see BmlStyle-for-mod-makers.txt.

Changes
  1.6.1 : emoji codes with numbers or signs (:100: :+1:) show as pictures too.
  1.6 : lines with SkloGraphics emoji codes show the pictures again (emojiLines).
  1.5 : black chat text fixed (noBlackChat).
  1.4 : a window can be refreshed in place (used by Sermon Style).
  1.3 : player groups moved to their own mod, Player Groups.
  1.2 : coloured log in, log out and lost link lines; dark text colours are made lighter; live timers for mods.
  1.0, 1.1 : first versions.

Licence: MIT. You may use the code in your own mods: credit all the makers and say their code is under the MIT
licence (keep the licence text with it). Code: https://github.com/axeblade346/WurmUnlimitedMods
