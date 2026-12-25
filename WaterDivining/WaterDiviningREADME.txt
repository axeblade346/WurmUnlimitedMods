Water divining ( V#: 1.3.4 ) by Axeblade
=========================================

Finds the water source for a well from your pendulum readings.

Install : put the mods folder from the zip into your WurmLauncher folder (next to the other mods),
so you get mods\divining.properties and mods\divining\divining.jar.

How to use
- Use a pendulum as usual (right-click it, Use). Stand still until it answers.
- Each answer is read from the Event tab with the tile you stood on, and deed flags are put on the
  tiles where the water source can be. The Event tab says how many tiles are left and where.
- Walk into the marked area and use the pendulum again. Repeat until one tile is left: it gets an
  unfinished stone well named "Water source (divining)" (the other markers are taken away then), and the
  Event tab gives its coordinates and direction from you.

Markers (hover one to see what it is)
- Green deed flag (arrow) : can be the water source, fits every reading.
- Yellow deed flag ("perim") : the readings do not all fit one water source. There is probably more than
  one nearby (the pendulum always answers about the nearest one); these tiles fit the most readings.
- With more than 60 possible tiles only the edge of the area is marked.
- Red deed flag ("DEED") : where you took a reading.
- Unfinished stone well : the water source, once found. The other markers are taken away then.
- Every marker is put both on the surface and on the cave floor below it (where there is open cave), so
  you see both at once from wherever you are: from in a cave you see the surface ones out of the entrance,
  and from outside the cave ones through it. Rock hides the rest. A water source counts on both levels and
  is often near a cave entrance. Cave markers need the game's cave data, which it has around you when you
  are in or near a cave; markers are put up again as you walk and when you go into or out of a cave.
- They exist only in your client, like the deed markers the server shows, and clear with 'divine reset'.

What the pendulum answers (from the server code)
- now swings frantically : the water source is on your tile
- swings rapidly back and forth : 1 tile away
- is swinging in a circle : 2 tiles away
- is starting to move : 3 or 4 tiles away
- faint tugs : 5 tiles up to the pendulum's range (9 to 12 tiles, by material; 10 for most)
- seems dead : no water within range, or a failed roll even with water nearby. It is not used.
Distance counts the larger of the east-west and north-south steps, so a diagonal tile is 1 away.
The pendulum answers about the water source nearest to you in a straight line.

Console (F1)
- divine : where the search stands, and the commands
- divine list : every reading and every tile still possible (coordinates you can copy)
- divine undo : remove the last reading
- divine reset (or divine clear) : clear the readings and markers now. They also clear themselves
  15 minutes after the last reading (clearAfterMinutes in divining.properties, 0 = never), and a
  reading far from the earlier ones starts a new search by itself.
- divine range <9-12> : how far "faint tugs" reaches for your pendulum's material
- divine show on|off : markers or not
- divine test : a marker on each of the 9 tiles around you (to check markers show), again to remove
- divine debug : what the mod is doing (send this to Axeblade if markers do not show)

Coordinates
The mod uses the tile you actually stand on. A position shown with one decimal (like the compass
mouse-over "123.96 / 456.20" rounded to "124.0") can be a tile off: the tile is the whole number part
before any rounding.

The mod only reads messages and your position. It sends nothing to the server and does not move
your character. Right-clicking a marker asks the server about an item it does not have, which does nothing.

Changes
- 1.3.4 : same mod as 1.3.3. The only change is the licence: it now comes with the MIT licence.

Licence: MIT. You may use the code in your own mods: credit all the makers and say their code is under the MIT
licence (keep the licence text with it). Code: https://github.com/axeblade346/WurmUnlimitedMods
