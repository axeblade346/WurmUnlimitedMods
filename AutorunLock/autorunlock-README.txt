Autorun lock 1.5.5 - a client mod for Wurm Unlimited
by Axeblade (axeblade346 on the Sklotopolis forums)

What it does
- Autorun on and off from the "Autorun lock" window (Options menu, or the console: arl gui), as well as with
  your own autorun key (X).
- Lock direction: while autorun is on you keep going the way you faced when it started, turned onto the
  nearest compass point (N, NE, E, SE, S, SW, W, NW) if you like, and steered back onto the straight line when a
  slope, fence or creature pushes you aside. Turn with the mouse and the lock takes the new way once you stop
  turning (or switch "Mouse re-aims" off to hold the way). Riding and driving work too: the mod then holds the way
  with the turn keys (A, D). Turn with A or D yourself, and the way you face when you let go is held.
- Ore veins: in a cave autorun slows down and stops before an ore vein on the way ahead. Plain cave walls are left alone.
- Stop at slopes: autorun stops before land steeper than Max slope (20 dirt per tile by default), uphill,
  downhill or both. Start it again on the spot and it carries on (you meant it).
- Thorn bushes: autorun stops before thorn bushes on the way ahead. Route-around steering is disabled.
- Stuck: when autorun is on but you have not left your tile for 8 seconds, you get a text and a bell (or it stops).
- Open bridge sections: autorun stops one tile before a section that is missing or not finished.
- Slow at joins: where road and bridge (or bridge and building) join, autorun stops 3 tiles before it, goes over it
  in small taps until you are a tile past it, then runs at full speed again. When riding or driving by default;
  also on foot with "Always". Press forward, back or your autorun key to end the tapping.
- Water: on foot or riding, autorun stops one tile before water deeper than "Wade up to" (0.5 m by default). Start
  it again there and it carries on. Depths come from the land round you, so no web map is needed.
  On a boat slopes under water don't count, and autorun stops before land or water less deep than the boat
  needs. On a crocodile land and water are both fine. "Travel on" sets it by hand for anything else.
- Go to: type part of a deed's name (from the web map's deed list) or a tile as x, y. You see how far and which way,
  and autorun stops when you get there. It does not steer you there.
- Wrong-way warning: a text and a bell when autorun takes you the wrong way, for Go to, or else for the way the
  Waypoint Beam mod shows (when it is installed). It never turns you.
- Where you are: your tile, the way you face, and the nearest highway tile within 20 tiles (or "you are on one"),
  in the window and when the mouse is over the compass.
  The highways come from the Sklotopolis web map (highways.json), read by this mod itself.

Console (arl or autorunlock)
  arl gui | on | off | toggle | lock on/off | snap on/off | line on/off | slopes on/off | slope <dirt> |
  range <tiles> | gaps on/off | joins riding/always/off | water auto/land/boat/both | shallows on/off | stopwater on/off |
  goto <deed or x, y> | goto off | warn on/off | bell on/off | stuck warn/stop/off | where | save

Changes
  1.5.5 : ore veins in caves: faster than 30 km/h it slows down from 2 tiles before a vein so you can turn, and it
        stops 0.3 tile before it (from the front of a wagon or cart). Plain cave walls are left alone.
  1.5.4 : Lock direction now works riding and driving too: the mod holds the way with the turn keys (A, D);
        turn with A or D yourself and the way you face when you let go is held.
  1.5.3 : slopes are measured along the line you walk; a steeper tile beside it no longer stops you, and a slope
        equal to Max slope is allowed.
  1.5.2 : turning with the mouse while autorun is on is kept as it is, no longer pulled back to a compass point;
        always stops before thorn bushes and never steers round them (no setting).
  1.5.1 : the window opens at login only if it was open when you last logged out.
  1.5 : cave entrances: the slope of the cave's own floor counts, not the hill above it (in caves too); a mount stops
        running for sharp turns round thorns, turns, and runs on, back onto the old line.
  1.4 : thorn bushes are seen 10 tiles ahead and gone round when riding and driving too, always back onto the old
        line; a warning when autorun is on but you stay on one tile. The Trees switch is gone.
  1.3 : stops before deep water on foot and riding; the window shows what the water settings do now.
  1.2 : bridges (open sections and joins), boats and crocodiles, Go to with deeds, wrong-way warning;
        no more false slope stops on bridges.
  1.1 : goes round thorn bushes (and trees, if you like).

Works next to other mods
- It does not use the mod loader's registerHook and does not change the player's own code: it only adds a line at
  the end of the HUD's tick, the HUD's start and the compass's mouse-over, and sets the player's autorun and
  heading from there. SkloGraphics' hold-X align and Loot Map Assistant keep their own hooks.
- Its start-up class names none of the game's classes, so it cannot freeze them for FixVBO or SkloGraphics.
- With SkloGraphics' hold-X align: a tap of X is enough, the lock does the aligning. Holding X still works; the
  lock waits until SkloGraphics has turned you, then holds that way.

Install (with the game client closed)
  WurmLauncher\mods\autorunlock.properties
  WurmLauncher\mods\autorunlock\autorunlock.jar
  WurmLauncher\mods\autorunlock-README.txt
Mod Profiles adds new mods to every player as they are (on) the first time.

Licence: MIT. You may use the code in your own mods: credit all the makers and say their code is under the MIT
licence (keep the licence text with it). Code: https://github.com/axeblade346/WurmUnlimitedMods
