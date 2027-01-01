Lighthouse 1.2.1, by Axeblade (axeblade346)
A client mod for Wurm Unlimited : a lit streetlamp with the right name becomes a lighthouse with a turning light.

SETTINGS WINDOW (new in 1.2.0)
Every setting in one window : main menu > Mod settings > Lighthouse, or type "lighthouse gui" in the console (F1).
A change works at once and is saved in the .properties file; the few that wait for the next login say so when you hover
their name. Undo brings back what you had when you opened the window, Defaults the mod's own settings.

HOW TO USE IT
Place a streetlamp, light it, right-click it and pick Lighthouse... : choose a name, the number of beams and pulse, and
press Rename. The mod renames the lamp with the game's own Rename, so only the lamp's last owner (or a GM) can do it.
You can also rename the lamp yourself. The name says what it does :
  Lighthouse               1 beam
  Lighthouse 2             2 beams, opposite each other
  Lighthouse 8             8 beams, one every 45 degrees (8 is the most, a higher number gives 8)
  Lighthouse 8 Pulse       the same, and the light slowly dims to off and comes back to full
  Lighthouse North 2       a name of your own in between works as well
The server takes at most 20 letters, and the number and Pulse count as well.
All four street lamps work, in every metal and colour : lamp, hanging lamp, torch lamp and imperial street lamp.
Renaming it to something else, or putting the lamp out, turns the lighthouse off. Only players with this mod see the
turning light, and players with an older version of it see 1 beam.

WHAT YOU SEE
1. A turning beam in the air, and a flash when it passes you. This is the part you see from far away.
2. A soft glow that goes round the lamp together with the beam. With more beams it stays at the lamp.
3. A light for each beam that sweeps over the ground and walls. The nearest lighthouses use SkloGraphics' own spotlights
   (1.1 or newer, with its vehicle lamps or flashlight on). It shows 12 in all, so the other lighthouses use the game's
   own softer lights, and so do all of them without SkloGraphics.

REMEMBERED LIGHTHOUSES
The server only sends lamps that are near you, so be close to a lighthouse once, lit or not. From then on the mod remembers it
(after a restart as well) and keeps showing its beam from farther away, up to the setting rememberedDistance (in tiles), so you can steer by them at sea. If one goes out or is moved while you are away, you only notice when
you come near it again. To turn this off : lighthouse rememberLighthouses false
They are kept in mods/lighthouse/lighthouses.txt, for each server. Lighthouses in caves are not remembered.
Every lamp with a lighthouse name is remembered. It is forgotten when you come near and it is gone or has another name.
The server puts most lamps out by day, so a lamp you see off by day still shows its beam at night. A lamp that is off
between 20:00 and 4:00 should have been lit : it stays in the list, but shows no beam until you see it lit again.
A lamp you only saw while it was off can show in the wrong colour, until you see it lit once.

CONSOLE
lighthouse                      what is on, and a list of the lighthouses near you and the remembered ones, nearest first :
                                X, Y and Z as /gps shows them (Z = height above water of the ground at the lamp, in
                                dirt), how far away, and a link to the web map. Sklotopolis sends the link of its map
                                when you log in and with /gps. On servers that don't send one there is no link.
lighthouse on / off             the whole mod
lighthouse forget               forgets the remembered lighthouses of this server
lighthouse reload               reads mods/lighthouse.properties again
lighthouse turnSeconds 20       changes any setting at once and saves it, such as beams, colour, beamLength, beamBrightness

All settings are explained in mods/lighthouse.properties.

CHANGES
1.2.1  The settings window opens from main menu > Mod settings, together with the other mods.
1.2.0  A settings window with every setting : main menu > Mod settings > Lighthouse, or lighthouse gui in the console.
1.1.3  A lamp with a lighthouse name is remembered when you pass it, also when it is off.
       Fixed : a lighthouse was forgotten when you were near it just after 5:00, when the server puts the lamps out.
1.1.2  The console command lighthouse lists every lighthouse, near you or remembered, with its X, Y, Z, how far away it
       is and a link to the web map. It also says that you have to be close to a lighthouse once.
1.1.1  Thicker beams (setting beamWidth, now 20).
       Fixed : no moving light on the ground at some lighthouses when more than one was near, such as "Lighthouse 6 Pulse"
       next to "Lighthouse 3". There were not enough spotlights for all of them.
1.1.0  1 to 8 beams, from the number in the name. Pulse in the name makes the light dim and come back.
       Right-click a street lamp > Lighthouse... opens a window for the name, the beams and pulse, and renames the lamp.
       New setting : pulseSeconds. The setting beams can now be 1 to 8, for lighthouses without a number.
1.0.2  Fixed : a lit lamp was still seen as not lit. The mod now goes by "(lit)" in the name and the lamp's own flame,
       and the light starts at the flame.
1.0.1  Fixed : no lamp ever lit up as a lighthouse, because the mod looked for a sign of a lit lamp the server does not send.
       A lighthouse that is out by day stays remembered.
1.0.0  First version.

INSTALL
Close the game, then put the contents of the zip in the WurmLauncher folder.
