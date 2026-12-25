Sklo Planters 0.2
Put SkloPlanters.jar in WurmLauncher\userpacks with the game closed (needs the User Packs mod on the
normal client). Pottery planters holding woad, cocoa beans, nettles or any of the six mushrooms then
show a pot with that plant instead of a sack or "?".

Rebuilding the models (e.g. to change the style):
  1. edit planters.json (sizes, turns, positions of the plant copies)
  2. python build_planters.py "<your graphics_obj folder>" out
  3. for each out\<name>Planter.obj:  python wom_tool.py obj2wom <name>Planter.obj -o <name>Planter.wom
  4. put the .wom files in the jar's models\ folder next to mappings.txt
Contact: Axeblade.
Made by Axeblade (axeblade346 on the Sklotopolis forums).

The models are made from the game's own basil pot and plant models. Those belong to Code Club AB, so the MIT licence
can't cover them: it covers only the scripts, settings and mappings file.

Licence: MIT. You may use the code in your own mods: credit all the makers and say their code is under the MIT
licence (keep the licence text with it). Code: https://github.com/axeblade346/WurmUnlimitedMods
