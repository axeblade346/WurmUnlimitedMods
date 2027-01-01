Waypoint beam 2.7.0 - a pillar of light on a tile of your choice, seen from far away.
Original mod (1.0) by Meredit (Locath on Discord, Delulu on Sklotopolis Infinity 6). 2.0 to 2.4 by Axeblade.

NEW IN 2.7.0
Map waypoint (button next to Here, or console "waypoint pin"): the route and arrows lead to the waypoint set on
SkloGraphics' map (right-click the mini map or world map, Set waypoint here; the orange pin). Move the pin and the
way follows it. SkloGraphics draws its own beam there, so Waypoint Beam draws none. SkloGraphics takes the pin away
when you come within 3 tiles, or when you connect to a server; the route then stops. Set, Here or Go on a place stops
following the pin. Needs SkloGraphics 1.1.5 or later; without it the button says so.

NEW IN 2.6.0
The options window also has Look far ahead (farSlopes) and Arrows ahead (arrowsAhead). Every setting is now in the window.

Window: Options menu > Waypoint beam (console: waypoint gui).
  Waypoint: Tile X, Tile Y and Height (empty = on the ground). Set waypoint (or Enter in a box) puts the
            beam there and the green construction arrow (the highway-planning arrow) floats beside you,
            pointing at it, for 10 seconds. Here puts it on the tile you stand on. Show direction shows
            the arrow again. Clear hides the beam. The line below shows the waypoint, the beam and how
            far away it is (e.g. "85 tiles north-east"), drawn in the beam's colour.
  Beam:     Altar of Three (white light), Bone Altar (dark beam), Custom colour (the altar's beam in your
            colour: #HEX_Colour, HEX_Colour or R,G,B, e.g. #00FFAA, 00FFAA or 0,255,170), Rift, Christmas lights.
            The colour's name is drawn in that colour. Bright colours show best; very dark ones fade away.
  Name:     a name for the place (empty = "Tile x, y"). Enter renames the waypoint.
  Direction arrow: on/off, and how many seconds it stays (1 to 120).
  Take me home: Navigate On puts red arrows (the construction arrow in catseye red) above the ground (Arrow height, 0.5 m by default) along the way
            to the waypoint, about 45 tiles ahead of you. The way:
            - follows the server's highways as far as they help (Use highways; highways.json from the
              Sklotopolis web map, downloaded once per server and login),
            - off the highways never crosses a tile steeper than Max slope (20 dirt by default; the game only
              knows the land about 120 tiles around you). Further away the steepness is read off the shading of the
              web map's picture, or without a web map off the distant land the game draws at the horizon (one height
              for every 16 tiles, about 2400 tiles around you), so a long way goes around mountains and large
              waters. Steep land you came past is remembered until you log out. That is an estimate: steep land there costs
              more but is never a wall, and the way is corrected as you come near. When steep land shuts you in (a river
              bank, a terrace) the way takes the least steep way out, and the red line says how steep it gets,
            - goes around fences and walls, through gates you may open (Go around fences; the game's own list
              of fences and gates near you, the same one the Road Planner mod reads),
            - goes around water (Go around water): near you from the ground heights (under a metre deep
              is only a little worse than land), further away from the server's web map, where water is
              blue (downloaded once per server and login),
            - goes around deeds when that is not much longer (Go around deeds),
            - never goes through thorn bushes, which hurt and can kill (Go around thorns; the game knows the
              bushes about 120 tiles around you),
            - crosses water on bridges the game knows (near you): only finished bridge parts are walked, a bridge
              with a gap is gone around, and you get on and off a bridge only at its ends,
            - joins a highway where you stand and leaves it where it is nearest the waypoint; Highway cost %
              (75 by default) says how much longer a highway way may be and still be taken,
            - in a cave: goes over the open cave tiles the game knows (about 32 tiles around you), to the
              waypoint or the place that leaves the least to go (a cave exit counts too); arrows on the cave floor,
            - Travel (Automatic by default; or Over land, By boat, Crocodile): the game says what you are on.
              On a boat the way keeps to water deep enough for that boat (the game tells the mod: half a metre
              for small boats, two for the larger ones), whatever the slope under it, and ends at the water nearest
              the waypoint; far away the web map shows where water is but not how deep. On a crocodile land and
              water count the same and slopes under water are ignored,
            - is planned again every 20 tiles you walk (Plan every), or at once if you leave it. Plan now
              plans it again. The red line shows tiles to go and how
              much of the way is on highways.
            - Bridge warnings: when the way reaches a bridge within 15 tiles, SLOW DOWN, BRIDGE AHEAD flashes
              red in the middle of the screen; SLOW DOWN SLOW DOWN, BRIDGE AHEAD, MISSING SECTIONS flashes red
              and green when that bridge has parts missing (being built or falling apart) but the way can still
              cross it.
            - Go to a deed's: where Go on a deed leads: its Token, the middle of the side Nearest to you, or where a
              Highway comes into it (the nearest side if none does).
  Web map of this server: only needed when the mod does not find the map by itself (it does on Sklotopolis).
            Map page: the address of the server's web map, such as https://otherlands.bdew.net/map/walden. Its deeds,
            highways and picture are looked for there. Deeds file and Map picture: only when those are not found.
            The picture is one full flat map or the first of its tiles (.../0.0.png); Picture is says which when the
            name does not. If a map has tiles in several qualities give the one with at least 1 pixel for each game
            tile (a 2048 map: 8 x 8 tiles of 256). Save keeps them for that server.
            Check again every: hours between downloads of the web map's files (6). Refresh web map downloads them now.
            The last good copy of each file is kept in mods\WaypointBeam\webmaps and used when the web map is
            offline, shows an error page or sends half a file; the web map is then tried again every half hour.
            The red and grey lines at the bottom say from when the data is.
  Places:   every waypoint you set is remembered (the last 100, newest first, in mods\WaypointBeam\places.txt).
            Favourites shows up to 10 favourites, Last 100 all places; < and > turn the pages.
            Deeds shows every deed of the server from its web map, the nearest first. Find shows only the
            names with that text in them. Go on a deed makes it the waypoint; Fav adds it to your favourites.
            Each place: its name (type a new one and press Enter to rename it), Go (it becomes the waypoint
            and where Navigate leads), Fav (favourite on/off), Beam (a favourite's own beam on/off; several
            favourites can show beams at once, besides the waypoint's), Col (the place's beam takes the beam and
            colour set above in the window), Forget (take it off the list).
  Names within: beams this many tiles from you or nearer (100 by default; 0 = none) show their name, in the
            beam's colour, with how many tiles away they are below it.
  Long lines wrap when the window is narrow. The bottom line is green when a change was accepted
  ("colour : #00FFAA (not saved yet)") and red when something is wrong
  ("colour : not a colour (use #HEX_Colour, HEX_Colour or R,G,B)").
  Save writes mods/WaypointBeam.properties (only those lines change, comments stay). Reset reads it again.

Console (F1): waypoint (status) | waypoint set <x> <y> [h] | waypoint here | waypoint beam <altar|bone|colour|rift|xmas>
  | waypoint colour <#HEX_Colour|R,G,B> | waypoint nav [on|off] | waypoint deed <name> | waypoint pin | waypoint map [webMap|deeds|mapImage|mapType|highways <address>] | waypoint arrow | waypoint gui | waypoint save | waypoint clear | waypoint on
  ("wp" works in place of "waypoint").

Notes: the game only knows the ground height near you, so a far-away beam starts below the ground (it still
shows) and settles on the ground when you come within about 50 tiles. The beam shows on the surface, not in
caves. It is only on your screen; nobody else sees it.
Web map: the mod reads the Sklotopolis web map itself (no other mod needed). The game says which server you
are on; https://web.game.sklotopolis.com/unlimited/<n>/ holds its deeds.json, highways.json and
mapdump-flat.png (1 Login, 2 Liberty, 3 Novus, 4 Caza; the newest folder is Infinity, the one before it Old
Infinity). Another server: webMap.<Server_name>=https://.../unlimited/<n>/ in WaypointBeam.properties.
Other web maps: set deeds.<Server_name>=, highways.<Server_name>= and mapImage.<Server_name>= to a web address,
a file on your computer or a file name in mods\WaypointBeam. Web map makers write their files in different
ways, so the mod reads them loosely: JSON or JavaScript files, the usual names for the numbers (x/startX/x1,
tilesWest/west ...), roads as start and end or as lists of points (GeoJSON too), and the map as one picture
(png/jpg) or as map tiles ({z} {x} {y} in the address, zoom levels or map sizes; or only {x} and {y}, as
WurmMapGen's images/{x}-{y}.png). WurmMapGen maps (data/villages.json, images/map_full.png) work with only
webMap.<Server_name>= set. So do bdew's maps (Otherlands: config.json, sections-flat/0.0.png): their Road
picture shows the highways in red, and what is under the red on the flat picture tells a bridge, a road and a
tunnel apart. The server's name is the one the game shows. Without a highways file the roads are read off the map picture: tiles in the game's
road colours (cobblestone, slabs, planks, gravel ...) become roads. Those are all roads, not only highways,
and a road under trees or across a bridge may show gaps, so the way is a little rougher there.
Take me home is a guide, not a guarantee: fences are only known near you (the way is planned again as you
walk), trees and rocks are not known, and the highways and water come from the server's web map, which may
be a little behind the game.

Install: copy WaypointBeam.properties, WaypointBeam-README.txt and the WaypointBeam folder into WurmLauncher\mods.
Uninstall: delete WaypointBeam.properties and the WaypointBeam folder.
