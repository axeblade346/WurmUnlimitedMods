Guard Gear 0.6.1 (proof of concept) - by Axeblade

What it does
  Tower and kingdom guards that wear or hold gear are drawn with the game's own player body and dressed in that
  gear: armour, helmets, weapons, bows, shields. They use the player animations. Helmets hide hair, face and beard
  the same way they do on players. Guards without gear keep their normal look. Spirit templars are not changed.
  Each dressed guard gets its own face, hair, hair colour, skin, eyes and eye colour (and a beard for male guards),
  worked out from the guard's id, so the same guard keeps the same look. Nothing is stored in a file.
  Guards with gear also get their kingdom's tabard (on your screen only: the server won't let guards wear one).
  Text above guards' heads ("Guard" by default, colour of your choice) marks them as guards, not players.
  Player made kingdoms have no guard models of their own in Wurm Unlimited, so their guards look like their base
  kingdom's. A server pack's own guard model gets the plain player body and random colours (or its own settings).
  Guards of the same kingdom tower look alike (one skin colour, a few hair colours each), set in guardgear.properties.
  The mod uses only the game's own models, textures and animations: it has no model, texture or animation files.

What the server does (not the mod)
  Guards really fight with the weapons they are given (axe and halberd "cut", a maul "mauls") and hit much harder
  than unarmed guards ("hits"). Shields block but never bash. Bows are only for looks: guards always fight in melee.
  A shield given to a guard is not sent to players watching; it shows after a relog or leaving range and coming back.

Settings window
  Options menu > Guard Gear options (console: guardgear gui).
  On/Off buttons change things straight away; text boxes on Enter or with Apply.
  Save writes them into mods\guardgear.properties (only those lines change, comments stay); Reset goes back to the file.
  Refresh runs the console's refresh command (redraws the world).

Status
  Proof of concept, for a home test server only.

Console
  guardgear        - how many guards are known and dressed
  guardgear on|off - switch dressing new guards on or off
  guardgear gui    - open or close the settings window

Log
  mods\guardgear\guardgear.log

Install (client closed)
  Put the guardgear folder and guardgear.properties in WurmLauncher\mods, and this readme in WurmLauncher\mods.

Remove (client closed)
  Delete mods\guardgear, mods\guardgear.properties and this readme.

0.6.1: its window stays open or closed as you left it at the next login, and it now comes with the MIT licence.

Licence: MIT. You may use the code in your own mods: credit all the makers and say their code is under the MIT
licence (keep the licence text with it). Code: https://github.com/axeblade346/WurmUnlimitedMods
