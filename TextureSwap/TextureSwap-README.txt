Texture Swap 1.1.3 - swap any texture or model in Wurm Unlimited for another one (client mod)
=========================================================================================

By Axeblade. Bugs and questions: axeblade346 on the Sklotopolis forums, axeblade on the Wurm modding Discord.

What it does
  You write lines like the game's own mappings.txt in
      WurmLauncher\mods\textureswap\textureswap-mappings.txt
  and the game loads the file you named instead of its own one. Only your screen changes; the server and
  other players see nothing. Nothing in the game's own files is changed.

  Two kinds of lines:
    model.creature.quadraped.horse.hell.ash = creatures/horse/hellHorse.wom?horseMat.texture=HellHorse_blood.dds
        a resource name (left part of a mappings.txt line) now points to another file. The ?material.texture=
        overrides work the same as in mappings.txt.
    HellHorse_mat.dds = HellHorse_gold.dds
        a file is swapped wherever it is used: every model that asks for HellHorse_mat.dds gets
        HellHorse_gold.dds. Write the folder too (creatures/horse/HellHorse_mat.dds) to swap only that one file.

  The new file can be:
    * in the game's jars or packs (graphics.jar, pmk.jar, server packs, userpacks): write its path as in
      mappings.txt, or only its name when no other file has that name;
    * a loose file in mods\textureswap\files (found by its name, or sub-folder\name);
    * a loose file anywhere on your PC, with its full path (D:\My textures\red_horse.png).
  Textures: .dds .png .jpg .gif. Models: .wom, .dae, and .obj with its .mtl (turned into a .wom in memory).
  A loose model takes its textures from its own folder first, then from the game's jars, so a .obj exported
  from a game model works without copying its textures.
  .obj models have no skeleton, so animated creatures stand still in them; use a .wom made with the
  WOM-Converter (it keeps the skeleton) for those.

Change a creature's texture in game
  Right-click the creature > Change texture. Type or paste (Ctrl+V) where the new picture is and press Enter or
  Apply. Every creature with that model in view changes, and the line is saved in textureswap-mappings.txt.
    * File : a full path (D:\My textures\cow.png), a file in mods\textureswap\files, or one of the game's own
      files (HellHorse_gold.dds). Quotes around it are fine. A .dds must be saved as DXT1, DXT3 or DXT5.
    * Next part : for models with more than one picture (body, saddle, bags ...).
    * Original look : the game's own look again (the line in the list becomes a comment).
    * Edited the picture? Save it and press Apply again; the same file name is fine.
  A file the game can't read is refused with a red message, and nothing changes.

Console (F1)
  textureswap                       on/off and how many swaps are set
  textureswap reload                read textureswap-mappings.txt again
  textureswap on / textureswap off  switch all swaps on or off (saved in mods\textureswap.properties)
  textureswap list                  show the swap lines
  textureswap find <part of a name> list the game's files with that in their name (e.g. textureswap find hellhorse)
  textureswap reload changes the creatures in view whose own line changed. Other things already shown (items,
  buildings, and file = file swaps) keep their look until they are loaded again: log out and in to see it
  everywhere.

Log
  mods\textureswap\textureswap.log : each swap used, and each file that was not found, written once.

Install
  Needs Ago's client mod loader. Copy the mods folder of this zip into WurmLauncher (next to WurmLauncher.exe):
    WurmLauncher\mods\textureswap.properties
    WurmLauncher\mods\textureswap\textureswap.jar
    WurmLauncher\mods\textureswap\textureswap-mappings.txt
    WurmLauncher\mods\textureswap\files\
    WurmLauncher\mods\TextureSwap-README.txt
  When updating, keep your own textureswap-mappings.txt and files folder.
  With Mod Profiles: switch it on per player in the launcher's Mods window.

Source
  https://github.com/axeblade346/WurmUnlimitedMods (branch personal-testing, folder TextureSwap).

How it works
  Hooks the game's resource lookup: Resources.getResource (resource names), PackResourceUrl.derive /
  changeFilePath (files a model asks for) and FakeResourceUrl (loose files, .obj models served as .wom).
  The window also hooks the right-click menu (HeadsUpDisplay) and the list of creatures in view
  (ServerConnectionListenerClass.addTheCreature).

Changes
  1.1.3 (25 Dec 2026) fixed: a creature given a picture from a full path (D:\...) stood still in a T-pose.
      Loose .wom models keep their animations too.
  1.1.2 (19 Dec 2026) the window no longer opens by itself at login.
  1.1.1 (18 Dec 2026) fixed: the game crashed when you right-clicked a creature.
  1.1 (18 Dec 2026) right-click a creature > Change texture : a window to type the next picture file in, shown
      straight away. Fixed : .obj models, ?overrides on loose models and the game's textures on loose models did
      not work in the game. A full path works in ?material.texture=. An edited picture is loaded again.
  1.0 (16 Dec 2026) first version.
