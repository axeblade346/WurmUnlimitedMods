Texture Swap 1.0 - swap any texture or model in Wurm Unlimited for another one (client mod)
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

Console (F1)
  textureswap                       on/off and how many swaps are set
  textureswap reload                read textureswap-mappings.txt again
  textureswap on / textureswap off  switch all swaps on or off (saved in mods\textureswap.properties)
  textureswap list                  show the swap lines
  textureswap find <part of a name> list the game's files with that in their name (e.g. textureswap find hellhorse)
  Models and textures already shown keep their look until they are loaded again: after a change, log out and
  in (or walk away and come back) to see it everywhere.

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
  source\textureswap\*.java. Build against the game's own jars (Java 8):
    set WL=I:\SteamLibrary\steamapps\common\Wurm Unlimited\WurmLauncher
    set CP=%WL%\client.jar;%WL%\common.jar;%WL%\lib\javassist-3.23.1.jar;%WL%\lib\client-modlauncher-parent-0.10.1.jar
    javac --release 8 -d build -cp "%CP%" source\textureswap\*.java
    jar cf textureswap.jar -C build textureswap

How it works
  Hooks the game's resource lookup only: Resources.getResource (resource names), PackResourceUrl.derive /
  changeFilePath (files a model asks for) and FakeResourceUrl (loose files, .obj models served as .wom).

Changes
  1.0 (16 Dec 2026) first version.
