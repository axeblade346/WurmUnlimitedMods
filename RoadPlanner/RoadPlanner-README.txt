Road Planner 2.0.1 - client mod (formerly Survey Recorder) for Wurm Unlimited (Ago's client mod loader)

What it does
  * Saves every reading you take yourself (the "Your current coordinates are", "Dirt above rock"
    and "Height above water" lines) to  WurmLauncher\RoadPlanner\readings_<date>.csv
    (next to the mods folder; exports and roadplanner.log go there too)
    Open that file in the Sklotopolis Road planner page with "Open readings file".
  * Remembers the surface heights the game client receives around you while you play, and saves
    an area as a DeedPlanner-style .MAP with its place on the server built in.
    Load it in the Road planner page under "Deeds (DeedPlanner .MAP)": it is placed by itself.
    The same file opens in DeedPlanner 3: it also holds the trees, bushes, walls, fences, floors,
    roofs and a token (where you stand), the same as the game's own deed export or the LocalAreaExport mod.
    Buildings and trees are remembered as you travel (a new look around you every ~40 tiles you move),
    so 'rp export all' writes the whole trip, buildings included, into one file.
  * It never moves your character and never sends anything to the server by itself.

Install
  Copy the "mods" folder into your WurmLauncher folder, e.g.
    ...\steamapps\common\Wurm Unlimited\WurmLauncher\mods\roadplanner.properties
    ...\steamapps\common\Wurm Unlimited\WurmLauncher\mods\roadplanner\roadplanner.jar
  Updating from Survey Recorder: delete mods\surveyrec.properties and the mods\surveyrec folder
  (move your old readings_*.csv and .MAP files from it to WurmLauncher\RoadPlanner if you want them there).
  The client mod loader must be installed.

Console commands (F1) - type roadplanner, or rp for short
  rp export 40 roadplan   .MAP of 40 tiles around you (81 x 81), named roadplan_<date-time>.MAP
  rp export all           .MAP of everything remembered since you logged in
  rp readings on|off      save readings to the CSV (on by default)
  rp track west road      put the next readings in a track called "west road"
  rp status               what is remembered, how many readings were saved, where files go
  rp clear                forget the remembered terrain
  (roadplanner export 40 roadplan, roadplanner status ... work the same)

One key for a reading (no mod needed for this part): the game's console has a "say" command, so
  bind g "say /gps"
sends /gps each time you press G (use the command your server gives the readings with).

Limits
  * The game client is not sent the rock layer, so exports have surface heights only. Dirt depth
    comes from your readings.
  * Only ground within 100 tiles of where you have been is remembered (the client keeps a small
    area around you): walk or ride over an area before exporting it.
  * Each saved reading also prints the client's own height for that spot, so you can check that the
    export heights match "Height above water" (they should be the same number).

Source is in the "source" folder.

1.3: readings get a 7th column "where": surface, or cave when /gps gave no
"Dirt above rock" line (or after "You enter the cave."). The Road planner
keeps cave readings out of the surface ground and shows them as cave floor.

1.4: renamed to Road Planner (roadplanner.jar, roadplanner.properties). Files are saved in
WurmLauncher\RoadPlanner instead of mods\surveyrec. 
1.5: console commands are now "roadplanner ..." or "rp ..." (the old "survey ..." is gone).
Console messages start with [roadplanner].
1.6: files go to WurmLauncher\RoadPlanner (1.5 put them one folder higher, in Wurm Unlimited\RoadPlanner).
1.7: tile types. Each reading gets an 8th column "tile": the Wurm tile type of tile x,y
(the tile south-east of the corner you read), e.g. TILE_COBBLESTONE, TILE_TAR, TILE_CLAY, or in a
cave TILE_CAVE, TILE_CAVE_FLOOR_REINFORCED, TILE_CAVE_PREPATED_FLOOR_REINFORCED or a paving type.
Exports also remember the cave layer the client is sent (a 64 x 64 area around you while you are
in or near a cave): each open cave tile gets cave="<type>" caveFloor="<height>" on its ground line.
The Road planner page uses these for existing paved roads, tar and clay, and cave floors.
1.8: exports hold everything the game's deed export has (trees, bushes, walls, fences, floors, roofs,
a token where you stood), taken from the game's own exporter, so one file opens in both DeedPlanner 3 and the
Road planner page. Only for the part within about 100 tiles of where you stand when you export (the client
keeps nothing further out); farther parts of 'rp export all' have heights and ground only.
1.9: buildings and trees are remembered while you travel, like the heights, and saved as you go:
  rp record on|off     remember terrain, buildings and trees as you travel (on). Off: nothing new is
                       remembered and autosave pauses; readings are separate (rp readings).
  rp autosave 40       every 40 tiles you move, the 197 x 197 tiles around you are saved to
                       RoadPlanner\autosave\<server>_<date-time>\0001_x.._y...MAP (10-500, default 40).
  rp autosave off      no autosave files (rp export all still works from memory).
  Both settings are kept in RoadPlanner\settings.properties. A power cut or crash can't spoil a file:
  each one is written as <name>.MAP.part and only renamed to .MAP when it is complete.
  Each file is a full export (heights, ground, caves, trees, buildings) with its place on the server.
  'rp status' shows the counts; 'rp clear' forgets the memory (files stay).
  Each autosave writes a line in the console. It checks every 4 tiles or 2 seconds, so a wagon at full
  speed is followed. Logging in (you are at 0,0 for a moment), a teleport, death or respawn: it waits
  until the client holds most of the new area before saving or looking at buildings again, and never
  writes a file with no ground in it.

Combining files (tools folder, needs Python 3)
  Double-click Combine_MAPs.bat for everything in the RoadPlanner folder (your exports and all autosaves),
  or drag .MAP files or folders onto it. Results are saved in the RoadPlanner folder, not in autosave;
  earlier combined maps and grid squares are left out unless you drag them on yourself. Or:
    python combine_maps.py RoadPlanner\autosave -o whole_server.MAP
  Where files overlap the newer day wins; on the same day an autosave beats an export (rp export),
  whatever the time; otherwise the newer file wins. Damaged files (cut short or with zero bytes,
  e.g. from a power cut) are skipped and named; --use-partial uses their complete tiles instead.
  --area X0 Y0 X1 Y1 cuts one region out; --server NAME keeps one server's files only.
  Files that don't touch each other (after a teleport to spawn or your deed) go into one map with empty
  ground between them; --split writes one file per separate piece instead. Files with no tiles are skipped.
  --grid 256 cuts the result into 256 x 256 squares (named by their tiles) that share their edges:
  DeedPlanner 3 in the browser runs out of memory ("OOM") on big maps, and the PC version hangs above
  512 x 512 (slow even at 512): 256 x 256 squares (Grid_MAPs.bat) suit both.
  DeedPlanner's own exports and LocalAreaExport files have no place on the server and are skipped.
  The result opens in DeedPlanner 3 and the Road planner page; over 2048 tiles across may be slow there.

Cutting a deed or area out of a big map (tools folder, needs Python 3, no extra packages)
  Double-click Cut_MAP.bat (newest combined_*.MAP) or drag a .MAP onto it, then type a deed name (or part
  of it), "list" / "list TEXT" for the deeds on the map, or four numbers X1 Y1 X2 Y2 for an area of game
  tiles. A deed is cut with its perimeter and 20 tiles around it (it asks; any number works). Deeds,
  mayors and positions come from the server's deeds.json (web.game.sklotopolis.com, saved as
  deeds_<n>.json for offline use). Cuts go in the "cuts" folder, named <server>_<deed>_x.._y...MAP, and the
  <map> line inside holds server, deed, mayor and worldX/worldY. Or:
    python cut_map.py --deed "Castle Black" --margin 50
    python cut_map.py --area 600 440 700 520
    python cut_map.py --every-deed --margin 20      one file per deed on the map
    python cut_map.py --list oak
  If the download fails, save deeds.json from your browser and add --deeds deeds.json.
  Combine_MAPs.bat leaves the cuts folder alone.

Tile list in Excel (tools folder, needs Python 3, no extra packages)
  Double-click MAP_to_Excel.bat for the newest combined_*.MAP in the RoadPlanner folder, or drag .MAP files
  onto it. It saves <name>_tiles.xlsx next to the .MAP: one row per tile with X, Y (game coordinates),
  height (north-west corner), tile type (Oak tree, Tar, Clay, Cobblestone ...), trees & bushes, other
  objects, building parts (walls, floors, roofs, fences), cave tile and floor, and a map link (Infinity:
  andistyr's wu-map). Use Excel's filter arrows to find what you want; the Summary sheet counts each type.
  Plain grass, dirt, steppe, rock and sand with nothing on them are left out (--all keeps them; more than
  1,048,575 rows go on extra "Tiles 2" ... sheets). Or:
    python map_to_excel.py combined.MAP --only oak,tar        only tiles mentioning these words
    python map_to_excel.py combined.MAP --area 600 440 700 520
    python map_to_excel.py combined.MAP --link "https://example/#{x}_{y}"   or --no-link

2.0: a settings window: Options menu (Esc) > "Road planner". Ticks for record, autosave (with its
tiles) and readings, the track name, Export area (radius and name) / Export all / Status / Clear memory
(asks first), and a line showing what is remembered. Every control runs the same rp command, so the
window and the console always agree; settings are saved in RoadPlanner\settings.properties as before.

2.0.1: its window stays open or closed as you left it at the next login, and it now comes with the MIT licence.

Licence: MIT. You may use the code in your own mods: credit all the makers and say their code is under the MIT
licence (keep the licence text with it). Code: https://github.com/axeblade346/WurmUnlimitedMods
