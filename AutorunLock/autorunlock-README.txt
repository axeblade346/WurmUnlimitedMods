Autorun lock 1.3 - a client mod for Wurm Unlimited
by Axeblade (axeblade346 on the Sklotopolis forums)

What it does
- Autorun on and off from the "Autorun lock" window (Options menu, or the console: arl gui), as well as with
  your own autorun key (X).
- Lock direction: while autorun is on you keep going the way you faced when it started, turned onto the
  nearest compass point (N, NE, E, SE, S, SW, W, NW) if you like, and steered back onto the straight line when a
  slope, fence or creature pushes you aside. Turn with the mouse and the lock takes the new way once you stop
  turning (or switch "Mouse re-aims" off to hold the way). On foot only: riding and steering are left alone.
- Stop at slopes: autorun stops before land steeper than Max slope (20 dirt per tile by default), uphill,
  downhill or both. Start it again on the spot and it carries on (you meant it).
- Thorn bushes: while locked, autorun steers round thorn bush tiles two tiles ahead (they hurt you) and goes back
  onto its line after; if there is no way round, autorun stops. Trees can be gone round the same way (Trees, off
  by default).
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
  arl gui | on | off | toggle | lock on/off | snap on/off | line on/off | slopes on/off | thorns on/off | trees on/off | slope <dirt> |
  range <tiles> | gaps on/off | joins riding/always/off | water auto/land/boat/both | shallows on/off | stopwater on/off |
  goto <deed or x, y> | goto off | warn on/off | bell on/off | where | save

Changes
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
