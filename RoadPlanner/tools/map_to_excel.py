#!/usr/bin/env python3
"""
map_to_excel.py - list the tiles of a DeedPlanner .MAP (Road Planner autosave, export or combined file)
in an Excel sheet: X, Y, height, tile type, trees and bushes, other objects, building parts, cave tile,
and a map link. Filter the columns in Excel afterwards (Oak tree, Tar, Clay, Raspberry bush ...).

Usage:
  python map_to_excel.py                      newest combined_*.MAP next to this script
  python map_to_excel.py FILE.MAP             that file -> FILE_tiles.xlsx next to it
  options:
    --out FILE.xlsx        where to save
    --all                  every tile, also plain grass, dirt, steppe, rock and sand with nothing on them
    --only oak,tar,clay    only tiles where the tile type or an object or building part contains one of these words
    --area X1 Y1 X2 Y2     only tiles inside this box (game tile coordinates; X1,Y1,X2,Y2 works too)
    --link URL             map link, {x} and {y} are replaced, e.g. https://andistyr.github.io/wu-map/14903/#{x}_{y}
    --no-link              no map link column

Only Python itself is needed (no extra packages). Excel allows 1,048,575 rows per sheet: more rows go on
"Tiles 2", "Tiles 3" ... sheets.

Coordinates are game tile coordinates (what the game's "Your current coordinates" and the map sites use).
Height is the tile's north-west corner, as in the game.
"""
DP_NAMES = {
  'G': {
    'gr': 'Grass', 'di': 'Dirt', 'pd': 'Packed dirt', 'sa': 'Sand',
    'wa': 'Water', 'fo': 'Forest', 'ma': 'Marsh', 'st': 'Steppe',
    'tu': 'Tundra', 'fi': 'Field', 'bafi': 'Barley Field', 'cafi': 'Cabbage Field',
    'carfi': 'Carrot Field', 'cornfi': 'Corn Field', 'cottfi': 'Cotton Field', 'cufi': 'Cucumber Field',
    'gafi': 'Garlic Field', 'lefi': 'Lettuce Field', 'oafi': 'Oat Field', 'onfi': 'Onion Field',
    'pefi': 'Peapod Field', 'pofi': 'Potato Field', 'pufi': 'Pumpkin Field', 'refi': 'Reed Field',
    'rifi': 'Rice Field', 'ryfi': 'Rye Field', 'stfi': 'Strawberry Field', 'sufi': 'Sugarbeet Field',
    'tofi': 'Tomato Field', 'wefi': 'Wemp Field', 'whfi': 'Wheat Field', 'gv': 'Gravel',
    'cs': 'Cobblestone', 'rcs': 'Rough cobblestone', 'csr': 'Round cobblestone', 'sl': 'Stone slab',
    'msl': 'Marble slab', 'mb': 'Marble brick', 'ssl2': 'Slate slab', 'ssl': 'Slate brick',
    'sas': 'Sandstone slab', 'sab': 'Sandstone brick', 'pb': 'Pottery brick', 'pl': 'Planks',
    'tpl': 'Tarred Planks', 'ef': 'Enchanted forest', 'eg': 'Enchanted grass', 'lw': 'Lawn',
    'fm': 'Forest mycelium', 'my': 'Mycelium', 'wcaDoor': 'Wooden mine door', 'mcaDoor': 'Steel mine door',
    'scaDoor': 'Silver mine door', 'gcaDoor': 'Golden mine door', 'ro': 'Rock', 'cl': 'Cliff',
    'la': 'Lava', 'cy': 'Clay', 'mo': 'Moss', 'pe': 'Peat',
    'ta': 'Tar',
  },
  'F': {
    'wFloor': 'Wooden plank floor', 'sbFloor': 'Stone brick floor', 'sFloor3': 'Stone slab floor', 'pbFloor': 'Pottery brick floor',
    'mFloor': 'Marble slab floor', 'sFloor': 'Slate slab floor', 'sFloor2': 'Sandstone slab floor', 'wOpen': 'Wooden plank opening',
    'sbOpen': 'Stone brick opening', 'sOpen3': 'Stone slab opening', 'pbOpen': 'Pottery brick opening', 'mOpen': 'Marble slab opening',
    'sOpen': 'Slate slab opening', 'sOpen2': 'Sandstone slab opening', 'spStair': 'Spiral staircase', 'spbStair': 'Spiral staircase with banister',
    'spccStair': 'Spiral staircase (counterclockwise)', 'spbccStair': 'Spiral staircase with banister (counterclockwise)', 'stStair': 'Standalone staircase', 'stlStair': 'Standalone left staircase',
    'strStair': 'Standalone right staircase', 'wsStair': 'Wide staircase', 'wsbStair': 'Wide staircase (both banisters)', 'wslStair': 'Wide staircase (left banister)',
    'wsrStair': 'Wide staircase (right banister)', 'wStair': 'Wooden plank staircase', 'sbStair': 'Stone brick staircase', 'sStair3': 'Stone slab staircase',
    'pbStair': 'Pottery brick staircase', 'mStair': 'Marble slab staircase', 'sStair': 'Slate slab staircase', 'sStair2': 'Sandstone slab staircase',
    'wlStair': 'Wooden plank left staircase', 'sblStair': 'Stone brick left staircase', 'slStair3': 'Stone slab left staircase', 'pblStair': 'Pottery brick left staircase',
    'mlStair': 'Marble slab left staircase', 'slStair': 'Slate slab left staircase', 'slStair2': 'Sandstone slab left staircase', 'wrStair': 'Wooden plank right staircase',
    'sbrStair': 'Stone brick right staircase', 'srStair3': 'Stone slab right staircase', 'pbrStair': 'Pottery brick right staircase', 'mrStair': 'Marble slab right staircase',
    'srStair': 'Slate slab right staircase', 'srStair2': 'Sandstone slab right staircase', 'uFloor': 'Unfinished floor',
  },
  'W': {
    'wWall': 'Wooden wall', 'wWindow': 'Wooden window', 'wwWindow': 'Wooden wide window', 'wArch': 'Wooden arched wall',
    'wlArch': 'Wooden left arched wall', 'wrArch': 'Wooden right arched wall', 'wtArch': 'Wooden T arched wall', 'wDoor': 'Wooden door',
    'wCanopy': 'Wooden canopy', 'wdDoor': 'Wooden double door', 'wPort': 'Wooden portcullis', 'sWall': 'Stone wall',
    'sWindow': 'Stone window', 'sArch': 'Stone arched wall', 'slArch': 'Stone left arched wall', 'srArch': 'Stone right arched wall',
    'stArch': 'Stone T arched wall', 'sDoor': 'Stone door', 'sdDoor': 'Stone double door', 'sPort': 'Stone portcullis',
    'sOriel': 'Stone oriel', 'psWall': 'Plain stone wall', 'psWindow': 'Plain stone window', 'psnWindow': 'Plain stone narrow window',
    'psArch': 'Plain stone arched wall', 'pslArch': 'Plain stone left arched wall', 'psrArch': 'Plain stone right arched wall', 'pstArch': 'Plain stone T arched wall',
    'psDoor': 'Plain stone door', 'psdDoor': 'Plain stone double door', 'psPort': 'Plain stone portcullis', 'psBars': 'Plain stone barred wall',
    'psOriel': 'Plain stone oriel', 'dsWall': 'Slate wall', 'dsWindow': 'Slate window', 'dsnWindow': 'Slate narrow window',
    'dsArch': 'Slate arched wall', 'dslArch': 'Slate left arched wall', 'dsrArch': 'Slate right arched wall', 'dstArch': 'Slate T arched wall',
    'dsDoor': 'Slate door', 'dsdDoor': 'Slate double door', 'dsPort': 'Slate portcullis', 'dsBars': 'Slate barred wall',
    'dsOriel': 'Slate oriel', 'mbWall': 'Marble wall', 'mbWindow': 'Marble window', 'mbnWindow': 'Marble narrow window',
    'mbArch': 'Marble arched wall', 'mblArch': 'Marble left arched wall', 'mbrArch': 'Marble right arched wall', 'mbtArch': 'Marble T arched wall',
    'mbDoor': 'Marble door', 'mbdDoor': 'Marble double door', 'mbPort': 'Marble portcullis', 'mbBars': 'Marble barred wall',
    'mbOriel': 'Marble oriel', 'sbWall': 'Sandstone wall', 'sbWindow': 'Sandstone window', 'sbnWindow': 'Sandstone narrow window',
    'sbArch': 'Sandstone arched wall', 'sblArch': 'Sandstone left arched wall', 'sbrArch': 'Sandstone right arched wall', 'sbtArch': 'Sandstone T arched wall',
    'sbDoor': 'Sandstone door', 'sbdDoor': 'Sandstone double door', 'sbPort': 'Sandstone portcullis', 'sbBars': 'Sandstone barred wall',
    'sbOriel': 'Sandstone oriel', 'pbWall': 'Pottery wall', 'pbWindow': 'Pottery window', 'pbnWindow': 'Pottery narrow window',
    'pbArch': 'Pottery arched wall', 'pblArch': 'Pottery left arched wall', 'pbrArch': 'Pottery right arched wall', 'pbtArch': 'Pottery T arched wall',
    'pbDoor': 'Pottery door', 'pbdDoor': 'Pottery double door', 'pbPort': 'Pottery portcullis', 'pbBars': 'Pottery barred wall',
    'pbOriel': 'Pottery oriel', 'rsWall': 'Rounded stone wall', 'rsWindow': 'Rounded stone window', 'rsnWindow': 'Rounded stone narrow window',
    'rsArch': 'Rounded stone arched wall', 'rslArch': 'Rounded stone left arched wall', 'rsrArch': 'Rounded stone right arched wall', 'rstArch': 'Rounded stone T arched wall',
    'rsDoor': 'Rounded stone door', 'rsdDoor': 'Rounded stone double door', 'rsPort': 'Rounded stone portcullis', 'rsBars': 'Rounded stone barred wall',
    'rsOriel': 'Rounded stone oriel', 'rWall': 'Rendered wall', 'rWindow': 'Rendered window', 'rnWindow': 'Rendered narrow window',
    'rArch': 'Rendered arched wall', 'rlArch': 'Rendered left arched wall', 'rrArch': 'Rendered right arched wall', 'rtArch': 'Rendered T arched wall',
    'rDoor': 'Rendered door', 'rdDoor': 'Rendered double door', 'rPort': 'Rendered portcullis', 'rBars': 'Rendered barred wall',
    'rOriel': 'Rendered oriel', 'tWall': 'Timber wall', 'tWindow': 'Timber window', 'tArch': 'Timber arched wall',
    'tlArch': 'Timber left arched wall', 'trArch': 'Timber right arched wall', 'ttArch': 'Timber T arched wall', 'tDoor': 'Timber door',
    'tdDoor': 'Timber double door', 'tJetty': 'Timber jetty', 'tBalcony': 'Timber balcony', 'lsFence': 'Low stone wall',
    'stFence': 'Stone fence', 'sstFence': 'Slate fence', 'mstFence': 'Marble fence', 'sastFence': 'Sandstone fence',
    'pstFence': 'Pottery fence', 'rstFence': 'Rounded stone fence', 'restFence': 'Rendered fence', 'tsFence': 'Tall stone wall',
    'stsFence': 'Tall slate stone wall', 'mtsFence': 'Tall marble wall', 'satsFence': 'Tall sandstone wall', 'ptsFence': 'Tall pottery wall',
    'rtsFence': 'Tall rounded stone wall', 'retsFence': 'Tall rendered wall', 'tsPort': 'Portcullis', 'stsPort': 'Slate portcullis',
    'mtsPort': 'Marble portcullis', 'satsPort': 'Sandstone portcullis', 'ptsPort': 'Pottery portcullis', 'rtsPort': 'Rounded stone portcullis',
    'retsPort': 'Rendered portcullis', 'pFence': 'Palisade', 'pFenceG': 'Palisade gate', 'pFenceGU': 'Palisade gate (unfinished)',
    'wPar': 'Wooden parapet', 'sPar': 'Stone parapet', 'ssPar': 'Slate parapet', 'msPar': 'Marble parapet',
    'sasPar': 'Sandstone parapet', 'psPar': 'Pottery parapet', 'rsPar': 'Rounded stone parapet', 'resPar': 'Rendered parapet',
    'siPar': 'Stone and iron parapet', 'sParU': 'Stone parapet (unfinished)', 'ssParU': 'Slate parapet (unfinished)', 'msParU': 'Marble parapet (unfinished)',
    'sasParU': 'Sandstone parapet (unfinished)', 'psParU': 'Pottery parapet (unfinished)', 'rsParU': 'Rounded stone parapet (unfinished)', 'resParU': 'Rendered parapet (unfinished)',
    'cwFence': 'Crude wooden fence', 'cwFenceG': 'Crude wooden fence gate', 'gFence': 'Low roundpole fence', 'gFenceG': 'Low roundpole gate',
    'hgFence': 'High roundpole fence', 'wFence': 'Wooden fence', 'wFenceG': 'Wooden fence gate', 'iFence': 'Iron fence',
    'iFenceG': 'Iron fence gate', 'pbiFence': 'Pottery iron fence', 'pbiFenceG': 'Pottery iron fence gate', 'rsiFence': 'Rounded stone iron fence',
    'rsiFenceG': 'Rounded stone iron fence gate', 'siFence': 'Sandstone iron fence', 'siFenceG': 'Sandstone iron fence gate', 'seiFence': 'Slate iron fence',
    'seiFenceG': 'Slate iron fence gate', 'miFence': 'Marble iron fence', 'miFenceG': 'Marble iron fence gate', 'reFence': 'Rendered iron fence',
    'reFenceG': 'Rendered iron fence gate', 'hiFence': 'High iron fence', 'hiFenceG': 'High iron fence gate', 'pbhiFence': 'Pottery high iron fence',
    'pbhiFenceG': 'Pottery high iron fence gate', 'rshiFence': 'Rounded stone high iron fence', 'rshiFenceG': 'Rounded stone high iron fence gate', 'shiFence': 'Sandstone high iron fence',
    'shiFenceG': 'Sandstone high iron fence gate', 'sehiFence': 'Slate high iron fence', 'sehiFenceG': 'Slate high iron fence gate', 'mhiFence': 'Marble high iron fence',
    'mhiFenceG': 'Marble high iron fence gate', 'rehiFence': 'Rendered high iron fence', 'rehiFenceG': 'Rendered high iron fence gate', 'icFence': 'Chain fence',
    'sicFence': 'Slate chain fence', 'micFence': 'Marble chain fence', 'saicFence': 'Sandstone chain fence', 'picFence': 'Pottery chain fence',
    'ricFence': 'Rounded stone chain fence', 'reicFence': 'Rendered chain fence', 'curb': 'Curb', 'rFence': 'Low rope fence',
    'hrFence': 'High rope fence', 'wovFence': 'Woven fence', 'hHedge': 'High hedge', 'mHedge': 'Medium hedge',
    'lHedge': 'Low hedge', 'llHedge': 'Lavender hedge', 'hmHedge': 'High maple hedge', 'mmHedge': 'Medium maple hedge',
    'lmHedge': 'Low maple hedge', 'mcHedge': 'Medium camellia hedge', 'lcHedge': 'Low camellia hedge', 'hc2Hedge': 'High cedar hedge',
    'mc2Hedge': 'Medium cedar hedge', 'lc2Hedge': 'Low cedar hedge', 'hoHedge': 'High oleander hedge', 'moHedge': 'Medium oleander hedge',
    'loHedge': 'Low oleander hedge', 'hrHedge': 'High rose hedge', 'mrHedge': 'Medium rose hedge', 'lrHedge': 'Low rose hedge',
    'htHedge': 'High thorn hedge', 'mtHedge': 'Medium thorn hedge', 'ltHedge': 'Low thorn hedge', 'bFlowerbed': 'Blue flowerbed',
    'dFlowerbed': 'Dotted flowerbed', 'gFlowerbed': 'Greenish flowerbed', 'oFlowerbed': 'Orange flowerbed', 'pFlowerbed': 'Purple flowerbed',
    'wFlowerbed': 'White flowerbed', 'yFlowerbed': 'Yellow flowerbed', 'lWall': 'Log wall', 'lArch': 'Log arched wall',
    'lBalcony': 'Log balcony', 'lCanopy': 'Log canopy', 'lDoor': 'Log door', 'lDDoor': 'Log double door',
    'lDTArch': 'Log double T arched wall', 'lDWindow': 'Log double window', 'lWWindow': 'Log wide window', 'lWindow': 'Log window',
    'hlWall': 'Hardwood log wall', 'hlArch': 'Hardwood log arched wall', 'hlBalcony': 'Hardwood log balcony', 'hlCanopy': 'Hardwood log canopy',
    'hlDoor': 'Hardwood log door', 'hlDDoor': 'Hardwood log double door', 'hlDTArch': 'Hardwood log double T arched wall', 'hlDWindow': 'Hardwood log double window',
    'hlWWindow': 'Hardwood log wide window', 'hlWindow': 'Hardwood log window', 'blWall': 'Bark log wall', 'blArch': 'Bark log arched wall',
    'blBalcony': 'Bark log balcony', 'blCanopy': 'Bark log canopy', 'blDoor': 'Bark log door', 'blDDoor': 'Bark log double door',
    'blDTArch': 'Bark log double T arched wall', 'blDWindow': 'Bark log double window', 'blWWindow': 'Bark log wide window', 'blWindow': 'Bark log window',
    'rlWall': 'Rustic log wall', 'rlArch2': 'Rustic log arched wall', 'rlBalcony': 'Rustic log balcony', 'rlCanopy': 'Rustic log canopy',
    'rlDoor': 'Rustic log door', 'rlDDoor': 'Rustic log double door', 'rlDTArch': 'Rustic log double T arched wall', 'rlDWindow': 'Rustic log double window',
    'rlWWindow': 'Rustic log wide window', 'rlWindow': 'Rustic log window', 'blCWall': 'Bark log wall with chinking', 'blCArch': 'Bark log arched wall with chinking',
    'blCBalcony': 'Bark log balcony with chinking', 'blCCanopy': 'Bark log canopy with chinking', 'blCDoor': 'Bark log door with chinking', 'blCDDoor': 'Bark log double door with chinking',
    'blCDTArch': 'Bark log double T arched wall with chinking', 'blCDWindow': 'Bark log double window with chinking', 'blCWWindow': 'Bark log wide window with chinking', 'blCWindow': 'Bark log window with chinking',
    'hlCWall': 'Hardwood log wall with chinking', 'hlCArch': 'Hardwood log arched wall with chinking', 'hlCBalcony': 'Hardwood log balcony with chinking', 'hlCCanopy': 'Hardwood log canopy with chinking',
    'hlCDoor': 'Hardwood log door with chinking', 'hlCDDoor': 'Hardwood log double door with chinking', 'hlCDTArch': 'Hardwood log double T arched wall with chinking', 'hlCDWindow': 'Hardwood log double window with chinking',
    'hlCWWindow': 'Hardwood log wide window with chinking', 'hlCWindow': 'Hardwood log window with chinking', 'lCWall': 'Log wall with chinking', 'lCArch': 'Log arched wall with chinking',
    'lCBalcony': 'Log balcony with chinking', 'lCCanopy': 'Log canopy with chinking', 'lCDoor': 'Log door with chinking', 'lCDDoor': 'Log double door with chinking',
    'lCDTArch': 'Log double T arched wall with chinking', 'lCDWindow': 'Log double window with chinking', 'lCWWindow': 'Log wide window with chinking', 'lCWindow': 'Log window with chinking',
    'rlCWall': 'Rustic log wall with chinking', 'rlCArch': 'Rustic log arched wall with chinking', 'rlCBalcony': 'Rustic log balcony with chinking', 'rlCCanopy': 'Rustic log canopy with chinking',
    'rlCDoor': 'Rustic log door with chinking', 'rlCDDoor': 'Rustic log double door with chinking', 'rlCDTArch': 'Rustic log double T arched wall with chinking', 'rlCDWindow': 'Rustic log double window with chinking',
    'rlCWWindow': 'Rustic log wide window with chinking', 'rlCWindow': 'Rustic log window with chinking', 'wPlan': 'Wall plan',
  },
  'R': {
    'wRoof': 'Wood shingle roof', 'sRoof': 'Slate shingle roof', 'pRoof': 'Pottery shingle roof', 'tRoof': 'Thatched roof',
  },
  'O': {
    'sBucket': ('Small bucket', 'normal'), 'sBarrel': ('Small barrel', 'normal'), 'lBarrel': ('Large barrel', 'normal'), 'hTub': ('Huge tub', 'normal'),
    'hBarrel': ('Huge oil barrel', 'normal'), 'wBarrel': ('Small wine barrel', 'normal'), 'barRackE': ('Small barrel rack (empty)', 'normal'), 'barRack': ('Small barrel rack', 'normal'),
    'wineRackE': ('Wine barrel rack (empty)', 'normal'), 'wineRack': ('Wine barrel rack', 'normal'), 'aRack': ('Amphora rack', 'normal'), 'pRack': ('Planter rack', 'normal'),
    'eShelf': ('Empty shelf', 'normal'), 'arStandE': ('Armour stand (empty)', 'normal'), 'arStandF': ('Armour stand (full)', 'normal'), 'bRackE': ('Bow rack (empty)', 'normal'),
    'bRackF': ('Bow rack (full)', 'normal'), 'wRackE': ('Weapons rack (empty)', 'normal'), 'wRackF': ('Weapons rack (full)', 'normal'), 'pRackE': ('Polearms rack (empty)', 'normal'),
    'pRackF': ('Polearms rack (full)', 'normal'), 'fRackE': ('Fishing rod rack (empty)', 'normal'), 'fRackF': ('Fishing rod rack (full)', 'normal'), 'coffer': ('Coffer', 'normal'),
    'lChest': ('Large chest', 'normal'), 'sChest': ('Small chest', 'normal'), 'lmChest': ('Large magic chest', 'normal'), 'crateRackE': ('Crate rack, empty', 'normal'),
    'crateRackF': ('Crate rack, full', 'normal'), 'hCrate': ('Huge crate', 'normal'), 'lCrate': ('Large crate', 'normal'), 'sCrate': ('Small crate', 'normal'),
    'coffin': ('Coffin, stone', 'normal'), 'coffinSand': ('Coffin, sandstone', 'normal'), 'coffinMarble': ('Coffin, marble', 'normal'), 'coffinSlate': ('Coffin, slate', 'normal'),
    'bsbe': ('Bulk Storage Bin (empty)', 'normal'), 'bsbf': ('Bulk Storage Bin (full)', 'normal'), 'bsbUnit': ('Bulk Container Unit', 'normal'), 'bsbRack_full': ('Rack for empty bsbs (full)', 'normal'),
    'bsbRack_empty': ('Rack for empty bsbs (empty)', 'normal'), 'fsb': ('Food Storage Bin', 'normal'), 'wardrobe': ('Wardrobe', 'normal'), 'trashE': ('Trash heap (empty)', 'normal'),
    'trashF': ('Trash heap (full)', 'normal'), 'cupboard': ('Cupboard', 'normal'), 'aCupboard': ("Alchemist's cupboard", 'normal'), 'larder': ('Larder', 'normal'),
    'lsu': ('Large storage unit', 'normal'), 'coop': ('Chicken coop', 'normal'), 'ampSmall': ('Small pottery amphora', 'normal'), 'ampLarge': ('Large pottery amphora', 'normal'),
    'gAltar': ('Gold altar', 'normal'), 'sAltar': ('Silver altar', 'normal'), 'stAltar': ('Stone altar', 'normal'), 'sandAltar': ('Sandstone altar', 'normal'),
    'marbleAltar': ('Marble altar', 'normal'), 'slateAltar': ('Slate altar', 'normal'), 'wAltar': ('Wooden altar', 'normal'), 'cam': ('Camellia bush', 'bush'),
    'grape': ('Grape bush', 'bush'), 'laven': ('Lavender bush', 'bush'), 'rose': ('Rose bush', 'bush'), 'olea': ('Oleander bush', 'bush'),
    'thorn': ('Thorn bush', 'bush'), 'blueberry': ('Blueberry bush', 'bush'), 'hazel': ('Hazel bush', 'bush'), 'lingonberry': ('Lingonberry bush', 'bush'),
    'raspberry': ('Raspberry bush', 'bush'), 'willS': ('Willow tree (small)', 'tree'), 'will': ('Willow tree', 'tree'), 'willB': ('Willow tree (big)', 'tree'),
    'pineS': ('Pine tree (small)', 'tree'), 'pine': ('Pine tree', 'tree'), 'pineB': ('Pine tree (big)', 'tree'), 'oakS': ('Oak tree (small)', 'tree'),
    'oak': ('Oak tree', 'tree'), 'oakB': ('Oak tree (big)', 'tree'), 'mapleS': ('Maple tree (small)', 'tree'), 'maple': ('Maple tree', 'tree'),
    'mapleB': ('Maple tree (big)', 'tree'), 'cedarS': ('Cedar tree (small)', 'tree'), 'cedar': ('Cedar tree', 'tree'), 'cedarB': ('Cedar tree (big)', 'tree'),
    'birchS': ('Birch tree (small)', 'tree'), 'birch': ('Birch tree', 'tree'), 'birchB': ('Birch tree (big)', 'tree'), 'walnutS': ('Walnut tree (small)', 'tree'),
    'walnut': ('Walnut tree', 'tree'), 'walnutB': ('Walnut tree (big)', 'tree'), 'lindenS': ('Linden tree (small)', 'tree'), 'linden': ('Linden tree', 'tree'),
    'lindenB': ('Linden tree (big)', 'tree'), 'firS': ('Fir tree (small)', 'tree'), 'fir': ('Fir tree', 'tree'), 'firB': ('Fir tree (big)', 'tree'),
    'chestnutS': ('Chestnut tree (small)', 'tree'), 'chestnut': ('Chestnut tree', 'tree'), 'chestnutB': ('Chestnut tree (big)', 'tree'), 'appS': ('Apple tree (small)', 'tree'),
    'app': ('Apple tree', 'tree'), 'appB': ('Apple tree (big)', 'tree'), 'cherryS': ('Cherry tree (small)', 'tree'), 'cherry': ('Cherry tree', 'tree'),
    'cherryB': ('Cherry tree (big)', 'tree'), 'lemonS': ('Lemon tree (small)', 'tree'), 'lemon': ('Lemon tree', 'tree'), 'lemonB': ('Lemon tree (big)', 'tree'),
    'oliveS': ('Olive tree (small)', 'tree'), 'olive': ('Olive tree', 'tree'), 'oliveB': ('Olive tree (big)', 'tree'), 'orangeS': ('Orange tree (small)', 'tree'),
    'orange': ('Orange tree', 'tree'), 'orangeB': ('Orange tree (big)', 'tree'), 'coralS': ('Coral tree (small)', 'tree'), 'coral': ('Coral tree', 'tree'),
    'coralB': ('Coral tree (big)', 'tree'), 'desoS': ('Desolate tree (small)', 'tree'), 'deso': ('Desolate tree', 'tree'), 'desoB': ('Desolate tree (big)', 'tree'),
    'frondS': ('Frond tree (small)', 'tree'), 'frond': ('Frond tree', 'tree'), 'frondB': ('Frond tree (big)', 'tree'), 'rocktS': ('Rock tree (small)', 'tree'),
    'rockt': ('Rock tree', 'tree'), 'rocktB': ('Rock tree (big)', 'tree'), 'spikyS': ('Spiky tree (small)', 'tree'), 'spiky': ('Spiky tree', 'tree'),
    'spikyB': ('Spiky tree (big)', 'tree'), 'tulipS': ('Tulip tree (small)', 'tree'), 'tulip': ('Tulip tree', 'tree'), 'tulipB': ('Tulip tree (big)', 'tree'),
    'foun': ('Fountain, stone', 'normal'), 'founSand': ('Fountain, sandstone', 'normal'), 'founMarble': ('Fountain, marble', 'normal'), 'founSlate': ('Fountain, slate', 'normal'),
    'ofoun': ('Ornate fountain, stone', 'normal'), 'ofounSand': ('Ornate fountain, sandstone', 'normal'), 'ofounMarble': ('Ornate fountain, marble', 'normal'), 'ofounSlate': ('Ornate fountain, slate', 'normal'),
    'wfoun': ('Wall fountain, stone', 'normal'), 'wfounSand': ('Wall fountain, sandstone', 'normal'), 'wfounMarble': ('Wall fountain, marble', 'normal'), 'wfounSlate': ('Wall fountain, slate', 'normal'),
    'well': ('Well, stone', 'normal'), 'wellPott': ('Well, pottery', 'normal'), 'wellMarble': ('Well, marble', 'normal'), 'wellRend': ('Well, rendered', 'normal'),
    'wellRound': ('Well, rounded', 'normal'), 'wellSand': ('Well, sandstone', 'normal'), 'wellSlate': ('Well, slate', 'normal'), 'bearvbullhota': ('Bear vs Bull', 'normal'),
    'dragonhota': ('Dragon', 'normal'), 'dearhota': ('Deer', 'normal'), 'dogvboarhota': ('Dogs vs Boar', 'normal'), 'ladyvanahota': ('Lady vs Anaconda', 'normal'),
    'ladylakehota': ('Lady of the Lake', 'normal'), 'manvbearhota': ('Man vs Bear', 'normal'), 'nogumphota': ('Nogump', 'normal'), 'scorphota': ('Scorpion', 'normal'),
    'soldhota': ('Sol demon', 'normal'), 'wolfbisonhota': ('Wolf vs Bison', 'normal'), 'eaglearch': ('Statue of eagle', 'normal'), 'hatchlingarch': ('Statue of drake', 'normal'),
    'hellhorsearch': ('Statue of hell horse', 'normal'), 'worgarch': ('Statue of worg', 'normal'), 'foarch': ('Statue of Fo', 'normal'), 'libilaarch': ('Statue of Libila', 'normal'),
    'magarch': ('Statue of Magranon', 'normal'), 'vynarch': ('Statue of Vynora', 'normal'), 'guardarch': ('Statue of guard', 'normal'), 'kyklopsarch': ('Statue of kyklops', 'normal'),
    'fiendarch': ('Statue of lava fiend', 'normal'), 'lionarch': ('Statue of mountain lion', 'normal'), 'beastarch': ('Statue of rift beast', 'normal'), 'ticharch': ('Statue of Tich (metal)', 'normal'),
    'uniarch': ('Statue of unicorn', 'normal'), 'stattPumTerr': ('Statue of pumpkin terror', 'normal'), 'statBoy': ('Statue of boy', 'normal'), 'statDemon': ('Statue of demon', 'normal'),
    'statDog': ('Statue of dog', 'normal'), 'statGirl': ('Statue of girl', 'normal'), 'statHorse': ('Statue of horse', 'normal'), 'statNymph': ('Statue of nymph', 'normal'),
    'statTroll': ('Statue of troll', 'normal'), 'statTich': ('Statue of Tich (stone)', 'normal'), 'wagonFree': ('Freedom wagon', 'normal'), 'wagonJK': ('Jenn-Kellon wagon', 'normal'),
    'wagonHoTS': ('Horde of The Summoned wagon', 'normal'), 'wagonMR': ('Mol-Rehan wagon', 'normal'), 'wagonChee': ('Cheese wagon', 'normal'), 'sCart': ('Small cart', 'normal'),
    'lCart': ('Large cart', 'normal'), 'sTransportE': ('Ship transporter (empty)', 'normal'), 'sTransportL': ('Ship transporter (loaded)', 'normal'), 'cTransportE': ('Creature transporter (empty)', 'normal'),
    'cTransportL': ('Creature transporter (loaded)', 'normal'), 'col': ('Colossus', 'centered'), 'magCol': ('Magranon colossus', 'centered'), 'libCol': ('Libila colossus', 'centered'),
    'vynCol': ('Vynora colossus', 'centered'), 'foCol': ('Fo colossus', 'centered'), 'freeGT': ('Freedom guard tower', 'centered'), 'jkGT': ('JK guard tower', 'centered'),
    'hotsGT': ('HoTS guard tower', 'centered'), 'mrGT': ('MR guard tower', 'centered'), 'archGT': ('Archery tower', 'centered'), 'wBench': ('Wooden bench', 'normal'),
    'sBench': ('Stone bench', 'normal'), 'sBenchSand': ('Stone bench, sandstone', 'normal'), 'sBenchMarble': ('Stone bench, marble', 'normal'), 'sBenchSlate': ('Stone bench, slate', 'normal'),
    'stool': ('Stool', 'normal'), 'chair': ('Chair', 'normal'), 'aChair': ('Armchair', 'normal'), 'throne': ('Royal throne', 'normal'),
    'hChair': ('High chair', 'normal'), 'fhChair': ('Fine high chair', 'normal'), 'phChair': ("Pauper's high chair", 'normal'), 'rlChaise': ('Royal lounge chaise', 'normal'),
    'louChair': ('Lounge Chair', 'normal'), 'bed': ('Bed', 'normal'), 'cBed': ('Canopy bed', 'normal'), 'strawBed': ('Straw bed', 'normal'),
    'lTable': ('Large dining table', 'normal'), 'sTable': ('Small square table', 'normal'), 'rTable': ('Round table', 'normal'), 'tTable': ('Small tripod table', 'normal'),
    'bTable': ('Small bedside table', 'normal'), 'roundMTable': ('Round marble table', 'normal'), 'recMTable': ('Rectangular marble table', 'normal'), 'cTable': ('Cartography table', 'normal'),
    'hBook': ('High bookshelf', 'normal'), 'hBookE': ('High bookshelf (empty)', 'normal'), 'lBook': ('Low bookshelf', 'normal'), 'lBookE': ('Low bookshelf (empty)', 'normal'),
    'camp': ('Campfire', 'normal'), 'fPlace': ('Open fireplace, stone', 'normal'), 'fPlaceMarble': ('Open fireplace, marble', 'normal'), 'fPlacePott': ('Open fireplace, pottery', 'normal'),
    'fPlaceRend': ('Open fireplace, rendered', 'normal'), 'fPlaceSand': ('Open fireplace, sandstone', 'normal'), 'fPlaceRound': ('Open fireplace, rounded', 'normal'), 'fPlaceSlate': ('Open fireplace, slate', 'normal'),
    'bhLamp': ('Brass hanging lamp', 'normal'), 'bLamp': ('Brass lamp', 'normal'), 'b2hLamp': ('Bronze hanging lamp', 'normal'), 'cCandel': ('Copper candelabra', 'normal'),
    'gCandel': ('Golden candelabra', 'normal'), 'sCandel': ('Silver candelabra', 'normal'), 'iCandel': ('Iron candelabra', 'normal'), 's2Candel': ('Seryll candelabra', 'normal'),
    'chLamp': ('Copper hanging lamp', 'normal'), 'ghLamp': ('Gold hanging lamp', 'normal'), 'iLamp': ('Iron lamp', 'normal'), 'iiLamp': ('Iron imperial lamp', 'normal'),
    'itLamp': ('Iron torch lamp', 'normal'), 'sBrazier': ('Small brazier', 'normal'), 'mBrazier': ('Marble brazier pillar', 'normal'), 'mBrazierStone': ('Stone brazier pillar', 'normal'),
    'mBrazierRend': ('Rendered brazier pillar', 'normal'), 'mBrazierPott': ('Pottery brick brazier pillar', 'normal'), 'mBrazierRounded': ('Rounded stone brazier pillar', 'normal'), 'mBrazierSand': ('Sandstone brazier pillar', 'normal'),
    'mBrazierSlate': ('Slate brazier pillar', 'normal'), 'lAnvil': ('Large anvil', 'normal'), 'sAnvil': ('Small anvil', 'normal'), 'sCarpet': ('Small colourful carpet', 'normal'),
    'mCarpet': ('Medium colourful carpet', 'normal'), 'lCarpet': ('Large colourful carpet', 'normal'), 'mRug': ('Meditation rug', 'normal'), 'fmRug': ('Fine meditation rug', 'normal'),
    'bmRug': ('Beautiful meditation rug', 'normal'), 'emRug': ('Exquisite meditation rug', 'normal'), 'bwRug': ('Black wolf rug', 'normal'), 'mlRug': ('Mountain lion rug', 'normal'),
    'bbRug': ('Brown bear rug', 'normal'), 'bb2Rug': ('Black bear rug', 'normal'), 'tStand': ('Tapestry stand', 'normal'), 'tEhizellbob': ('Tapestry of Ehizellbob', 'normal'),
    'tEvening': ('Tapestry of Evening', 'normal'), 'tFaeldray': ('Tapestry of Faeldray', 'normal'), 'tMclavin': ('Tapestry of Mclavin', 'normal'), 'tRockcliff': ('Tapestry of Rockcliff', 'normal'),
    'tGreen': ('Green tapestry', 'normal'), 'tBeige': ('Beige tapestry', 'normal'), 'tOrange': ('Orange tapestry', 'normal'), 'tCavalry': ('Cavalry motif tapestry', 'normal'),
    'tFestivities': ('Festivities motif tapestry', 'normal'), 'tKyara': ('Battle of Kyara tapestry', 'normal'), 'tbFree': ('Freedom tall banner', 'normal'), 'tbJK': ('Jenn-Kellon tall banner', 'normal'),
    'tbHoTS': ('Horde of the Summoned tall banner', 'normal'), 'tbMR': ('Mol-Rehan tall banner', 'normal'), 'tbTRR': ('The Roman Republic tall banner', 'normal'), 'tbBL': ('Black Legion tall banner', 'normal'),
    'tbEbon': ('Ebonaura tall banner', 'normal'), 'tbEMR': ('Empire of Mol Rehan tall banner', 'normal'), 'tbJKPMK': ('Jenn Kellon tall banner', 'normal'), 'tbVD': ('Valhalla Descendants tall banner', 'normal'),
    'tbVDold': ('Valhalla Descendants tall banner (old)', 'normal'), 'tbLA': ('Legion of Anubis tall banner', 'normal'), 'tbAO': ('Apocalypse Order tall banner', 'normal'), 'tbTC': ('The Crusaders tall banner', 'normal'),
    'tbDD': ('Dreadnaught Dynasty tall banner', 'normal'), 'tbCK': ('Crow Kingdom tall banner', 'normal'), 'tbWU': ('Wurm University tall banner', 'normal'), 'tbMace': ('Macedon tall banner', 'normal'),
    'tbPand': ('Pandemonium tall banner', 'normal'), 'tbCheesePMK': ('Cheese tall banner', 'normal'), 'bBlank': ('Blank banner', 'normal'), 'bFree': ('Freedom banner', 'normal'),
    'bJK': ('Jenn-Kellon banner', 'normal'), 'bHoTS': ('Horde of the Summoned banner', 'normal'), 'bMR': ('Mol-Rehan banner', 'normal'), 'bTRR': ('The Roman Republic banner', 'normal'),
    'bBL': ('Black Legion banner', 'normal'), 'bEbon': ('Ebonaura banner', 'normal'), 'bEMR': ('Empire of Mol Rehan banner', 'normal'), 'bJKPMK': ('Jenn Kellon banner', 'normal'),
    'bVD': ('Valhalla Descendants banner', 'normal'), 'bVDold': ('Valhalla Descendants banner (old)', 'normal'), 'bLA': ('Legion of Anubis banner', 'normal'), 'bAO': ('Apocalypse Order banner', 'normal'),
    'bTC': ('The Crusaders banner', 'normal'), 'bDD': ('Dreadnaught Dynasty banner', 'normal'), 'bCK': ('Crow Kingdom banner', 'normal'), 'bWU': ('Wurm University banner', 'normal'),
    'bTK': ('Teutonic Knights banner', 'normal'), 'bKoS': ('Kingdom of Sol banner', 'normal'), 'bMace': ('Macedon banner', 'normal'), 'bPand': ('Pandemonium banner', 'normal'),
    'bCheese': ('Cheese banner', 'normal'), 'fBlank': ('Blank flag', 'normal'), 'fFree': ('Freedom flag', 'normal'), 'fJK': ('Jenn-Kellon flag', 'normal'),
    'fHoTS': ('Horde of the Summoned flag', 'normal'), 'fMR': ('Mol-Rehan flag', 'normal'), 'fTRR': ('The Roman Republic flag', 'normal'), 'fBL': ('Black Legion flag', 'normal'),
    'fEbon': ('Ebonaura flag', 'normal'), 'fEMR': ('Empire of Mol Rehan flag', 'normal'), 'fJKPMK': ('Jenn Kellon flag', 'normal'), 'fVD': ('Valhalla Descendants flag', 'normal'),
    'fVDold': ('Valhalla Descendants flag (old)', 'normal'), 'fLA': ('Legion of Anubis flag', 'normal'), 'fAO': ('Apocalypse Order flag', 'normal'), 'fTC': ('The Crusaders flag', 'normal'),
    'fDD': ('Dreadnaught Dynasty flag', 'normal'), 'fCK': ('Crow Kingdom flag', 'normal'), 'fWU': ('Wurm University flag', 'normal'), 'fTK': ('Teutonic Knights flag', 'normal'),
    'fKoS': ('Kingdom of Sol flag', 'normal'), 'fMace': ('Macedon flag', 'normal'), 'fPand': ('Pandemonium flag', 'normal'), 'fCheese': ('Cheese flag', 'normal'),
    'hive': ('Bee hive', 'normal'), 'petBowl': ('Pet bowl', 'normal'), 'graves': ('Gravestone, stone', 'normal'), 'gravesSand': ('Gravestone, sandstone', 'normal'),
    'gravesMarble': ('Gravestone, marble', 'normal'), 'gravesSlate': ('Gravestone, slate', 'normal'), 'pillStone': ('Pillar, stone', 'normal'), 'pill': ('Pillar, sandstone', 'normal'),
    'pillMarble': ('Pillar, marble', 'normal'), 'pillSlate': ('Pillar, slate', 'normal'), 'ePortal': ('Epic portal', 'normal'), 'lePortal': ('Large Epic portal', 'normal'),
    'aTarget': ('Archery target', 'normal'), 'pDoll': ('Practice doll', 'normal'), 'loom': ('Floor loom', 'normal'), 'sWheel': ('Spinning Wheel', 'normal'),
    'press': ('Press', 'normal'), 'token': ('Settlement token', 'centered'), 'vrBoard': ('Village recruitment board', 'normal'), 'wBowl': ('Washing bowl', 'normal'),
    'vMarker': ('Village marker', 'centered'), 'pMarker': ('Perimeter marker', 'centered'), 'cMarker': ('Construction marker', 'normal'), 'dioptra': ('Dioptra', 'normal'),
    'rPole': ('Range pole', 'normal'), 'skullDragon': ('Dragon skull', 'normal'), 'freedomBeacon': ('Beacon of Freedom', 'centered'), 'jackalBeacon': ('Beacon of Jackal', 'centered'),
    'jackalLode': ('Jackal lodestone', 'normal'), 'hitchingpost': ('Hitching post', 'normal'), 'hitchingPostF': ('Hitching post, full', 'normal'), 'feedingTroughEmpty': ('Feeding trough, empty', 'normal'),
    'feedingTroughFull': ('Feeding trough, full', 'normal'), 'forge': ('Forge, stone', 'normal'), 'forgelit': ('Forge, stone (lit)', 'normal'), 'forgePott': ('Forge, pottery', 'normal'),
    'forgeRend': ('Forge, rendered', 'normal'), 'forgeSand': ('Forge, sandstone', 'normal'), 'forgeRounded': ('Forge, rounded stone', 'normal'), 'forgeSlate': ('Forge, slate', 'normal'),
    'oven': ('Oven, stone', 'normal'), 'ovenlit': ('Oven, stone (lit)', 'normal'), 'ovenPott': ('Oven, pottery', 'normal'), 'ovenRend': ('Oven, rendered', 'normal'),
    'ovenSand': ('Oven, sandstone', 'normal'), 'ovenRounded': ('Oven, rounded stone', 'normal'), 'ovenSlate': ('Oven, slate', 'normal'), 'still': ('Still', 'normal'),
    'stilllit': ('Still (lit)', 'normal'), 'kiln': ('Kiln, stone', 'normal'), 'kilnPott': ('Kiln, pottery', 'normal'), 'kilnRend': ('Kiln, rendered', 'normal'),
    'kilnRound': ('Kiln, rounded stone', 'normal'), 'kilnSand': ('Kiln, sandstone', 'normal'), 'kilnSlate': ('Kiln, slate', 'normal'), 'smeStone': ('Smelter, stone', 'normal'),
    'sme': ('Smelter, pottery', 'normal'), 'smeRend': ('Smelter, rendered', 'normal'), 'smeSand': ('Smelter, sandstone', 'normal'), 'smeRounded': ('Smelter, rounded stone', 'normal'),
    'smeSlate': ('Smelter, slate', 'normal'), 'mstall': ('Market stall', 'normal'), 'belltower': ('Bell tower', 'normal'), 'bCage': ('Birdcage', 'normal'),
    'kStone': ('Keystone', 'normal'), 'kStonePott': ('Keystone, pottery', 'normal'), 'kStoneMarble': ('Keystone, marble', 'normal'), 'kStoneSand': ('Keystone, sandstone', 'normal'),
    'kStoneSlate': ('Keystone, slate', 'normal'), 'ygoat': ('Yule goat', 'normal'), 'yrein': ('Yule reindeer', 'normal'), 'vPottery': ('Valentine pottery', 'normal'),
    'gGnome': ('Garden gnome', 'normal'), 'gcgGnome': ('Green cap garden gnome', 'normal'), 'snowLantern': ('Snow lantern', 'normal'), 'marbplantempty': ('Marble Planter (empty)', 'normal'),
    'marbplantblue': ('Marble Planter (blue flowers)', 'normal'), 'marbplantdotted': ('Marble Planter (dotted flowers)', 'normal'), 'marbplantgreen': ('Marble Planter (greenish flowers)', 'normal'), 'marbplantorange': ('Marble Planter (orange flowers)', 'normal'),
    'marbplantpurple': ('Marble Planter (purple flowers)', 'normal'), 'marbplantwhite': ('Marble Planter (white flowers)', 'normal'), 'marbplantyellow': ('Marble Planter (yellow flowers)', 'normal'), 'lpEarth': ('Large planter', 'centered'),
    'hayStack': ('Hay Stack', 'normal'), 'hayBundle': ('Hay Bundle', 'normal'), 'flowerpotClay': ('Flowerpot (clay)', 'normal'), 'flowerpotEmpty': ('Flowerpot (empty)', 'normal'),
    'flowerpotBlue': ('Flowerpot (blue flowers)', 'normal'), 'flowerpotDotted': ('Flowerpot (dotted flowers)', 'normal'), 'flowerpotGreen': ('Flowerpot (greenish flowers)', 'normal'), 'flowerpotOrange': ('Flowerpot (orange flowers)', 'normal'),
    'flowerpotPurple': ('Flowerpot (purple flowers)', 'normal'), 'flowerpotWhite': ('Flowerpot (white flowers)', 'normal'), 'flowerpotYellow': ('Flowerpot (yellow flowers)', 'normal'), 'spiritcastle': ('Spirit castle, stone', 'normal'),
    'spiritcastlePott': ('Spirit castle, pottery', 'normal'), 'spiritcastleRend': ('Spirit castle, rendered', 'normal'), 'spiritcastleRounded': ('Spirit castle, rounded stone', 'normal'), 'spiritcastleSand': ('Spirit castle, sandstone', 'normal'),
    'spiritcastleMarble': ('Spirit castle, marble', 'normal'), 'spiritcastleSlate': ('Spirit castle, slate', 'normal'), 'spiritcottage': ('Spirit cottage, stone', 'normal'), 'spiritcottagePott': ('Spirit cottage, pottery', 'normal'),
    'spiritcottageRend': ('Spirit cottage, rendered', 'normal'), 'spiritcottageRounded': ('Spirit cottage, rounded stone', 'normal'), 'spiritcottageSand': ('Spirit cottage, sandstone', 'normal'), 'spiritcottageMarble': ('Spirit cottage, marble', 'normal'),
    'spiritcottageSlate': ('Spirit cottage, slate', 'normal'), 'spiritmansion': ('Spirit mansion', 'normal'), 'spirithouse': ('Spirit house', 'normal'), 'shSign0': ('Shop sign (blank)', 'normal'),
    'shSign1': ('Shop sign (bowl)', 'normal'), 'shSign2': ('Shop sign (beer)', 'normal'), 'shSign3': ('Shop sign (bear and beer)', 'normal'), 'shSign4': ('Shop sign (crops)', 'normal'),
    'shSign5': ('Shop sign (construction)', 'normal'), 'shSign6': ('Shop sign (sleep)', 'normal'), 'shSign7': ('Shop sign (wine)', 'normal'), 'shSign8': ('Shop sign (coins)', 'normal'),
    'shSign9': ('Shop sign (horse)', 'normal'), 'shSign10': ('Shop sign (hunt)', 'normal'), 'shSign11': ('Shop sign (sword and bowl)', 'normal'), 'shSign12': ('Shop sign (lumber)', 'normal'),
    'shSign13': ('Shop sign (swordsmith)', 'normal'), 'shSign14': ('Shop sign (anvil)', 'normal'), 'shSign15': ('Shop sign (helmet)', 'normal'), 'shSign16': ('Shop sign (baker)', 'normal'),
    'shSign17': ('Shop sign (shipwright)', 'normal'), 'shSign18': ('Shop sign (anchor)', 'normal'), 'shSign19': ('Shop sign (pirate)', 'normal'), 'shSign20': ('Shop sign (mystery)', 'normal'),
    'shSign21': ('Shop sign (tailor)', 'normal'), 'shSign22': ('Shop sign (alchemy)', 'normal'), 'sSign': ('Small sign', 'normal'), 'lSign': ('Large sign', 'normal'),
    'pSign': ('Pointing sign', 'normal'), 'pavFree': ('Freedom pavilion', 'normal'), 'pavHoTS': ('HoTS pavilion', 'normal'), 'pavJK': ('JK pavilion', 'normal'),
    'pavMR': ('MR pavilion', 'normal'), 'mTentFree': ('Freedom military tent', 'normal'), 'mTentHoTS': ('HoTS military tent', 'normal'), 'mTentJK': ('JK military tent', 'normal'),
    'mTentMR': ('MR military tent', 'normal'), 'mTentCheese': ('Cheese military tent', 'normal'), 'expTent': ('Explorer tent', 'normal'), 'gTrellis': ('Grape trellis', 'normal'),
    'hTrellis': ('Hops trellis', 'normal'), 'iTrellis': ('Ivy trellis', 'normal'), 'rTrellis': ('Rose trellis', 'normal'), 'boatRB': ('Rowing Boat', 'floating'),
    'boatSB': ('Small sailing boat', 'floating'), 'boatCorb': ('Corbita', 'floating'), 'boatCog': ('Cog', 'floating'), 'boatKnarr': ('Knarr', 'floating'),
    'boatCara': ('Caravel', 'floating'), 'boatCCanoe': ('Crude canoe', 'floating'), 'sGate': ('Spirit gate', 'normal'), 'shrine': ('Shrine', 'normal'),
    'temple': ('Temple', 'normal'), 'pyl': ('Pylon', 'normal'), 'obel': ('Obelisk', 'normal'), 'sCatapult': ('Small catapult', 'normal'),
    'bRam': ('Battering ram', 'normal'), 'ballista': ('Ballista', 'normal'), 'trebuchet': ('Trebuchet', 'normal'), 'sDevice': ('Strange device', 'normal'),
    'acidTurret': ('Acid turret', 'normal'), 'fireTurret': ('Fire turret', 'normal'), 'frostTurret': ('Frost turret', 'normal'), 'lightningTurret': ('Lightning turret', 'normal'),
    'displayAxe': ('Axe display', 'normal'), 'displaySword': ('Sword display', 'normal'), 'waystone': ('Waystone', 'corner'), 'catseye': ('Catseye', 'corner'),
    'fruitPress': ('Fruit press', 'normal'), 'cheeseDrill': ('Cheese drill', 'normal'), 'bakingStone': ('Baking stone', 'normal'), 'catseyeGreen': ('Catseye (green)', 'corner'),
    'catseyeBlue': ('Catseye (blue)', 'corner'), 'dirtPile': ('Dirt pile', 'normal'), 'sandPile': ('Sand pile', 'normal'), 'itemPile': ('Pile of items', 'normal'),
    'netTrap': ('Net trap', 'normal'), 'axeTrap': ('Axe trap', 'normal'), 'manTrap': ('Man trap', 'normal'), 'knifeTrap': ('Knife trap', 'normal'),
    'stickTrap': ('Stick trap', 'normal'), 'bowTrap': ('Bow trap', 'normal'), 'scytheTrap': ('Scythe trap', 'normal'), 'corrosiveTrap': ('Corrosive trap', 'normal'),
    'ropeTrap': ('Rope trap', 'normal'), 'poleTrap': ('Pole trap', 'normal'), 'christmasTree': ('Christmas tree', 'normal'), 'santaFigurine': ('Figurine of Santa', 'normal'),
    'snowmanStatue': ('Snowman statue', 'normal'), 'merryWreath': ('Merry wreath', 'normal'), 'elfStatue': ('Statue of elf', 'normal'), 'giftBoxGreen': ('Gift box (green)', 'normal'),
    'giftBoxBlue': ('Gift box (blue)', 'normal'), 'giftBoxStriped': ('Gift box (striped)', 'normal'), 'giftBoxCandy': ('Gift box (candy)', 'normal'), 'giftBoxHolly': ('Gift box (holly)', 'normal'),
  },
}

import os, re, sys, time, glob, zipfile
from xml.sax.saxutils import escape

HERE = os.path.dirname(os.path.abspath(__file__))
LINKS = {'infinity': 'https://andistyr.github.io/wu-map/14903/#{x}_{y}'}   # server name (lower case) -> map link
PLAIN = {'TILE_GRASS', 'TILE_DIRT', 'TILE_STEPPE', 'TILE_ROCK', 'TILE_SAND', 'gr', 'di', 'st', 'ro', 'sa'}
MAX_ROWS = 1048575
NONE = ((), (), ())
# Wurm tile names that don't read well after the simple clean-up
TILE_NAMES = {'TILE_BUSH_RASPBERRYE': 'Raspberry bush', 'TILE_FIELD': 'Field', 'TILE_FIELD2': 'Field',
              'TILE_DIRT_PACKED': 'Packed dirt', 'TILE_HOLE': 'Mine entrance', 'TILE_CAVE': 'Cave',
              'TILE_CAVE_EXIT': 'Cave exit', 'TILE_CAVE_FLOOR_REINFORCED': 'Reinforced cave floor',
              'TILE_ENCHANTED_GRASS': 'Enchanted grass', 'TILE_PLANKS_TARRED': 'Tarred planks'}
TAG_KIND = {'hWall': 'wall', 'vWall': 'wall', 'floor': 'floor', 'roof': 'roof', 'hBorder': 'border', 'vBorder': 'border'}

def tile_name(wurm, ground):
    if wurm:
        if wurm in TILE_NAMES: return TILE_NAMES[wurm]
        n = wurm[5:] if wurm.startswith('TILE_') else wurm
        for kind in ('TREE_', 'BUSH_'):
            if n.startswith(kind):
                return n[len(kind):].replace('_', ' ').capitalize() + ' ' + kind[:-1].lower()   # TREE_OAK -> Oak tree
        if n.startswith('MINE_DOOR_'): return n[10:].capitalize() + ' mine door'
        return n.replace('_', ' ').capitalize()
    return DP_NAMES['G'].get(ground, ground or '')

def obj_name(oid):
    v = DP_NAMES['O'].get(oid)
    return v if v else (oid, '')

def part_name(tag, pid):
    k = {'hWall': 'W', 'vWall': 'W', 'floor': 'F', 'roof': 'R'}.get(tag)
    return (DP_NAMES[k].get(pid, pid) if k else pid) or tag

TILE_RE = re.compile(r'<tile\b([^>]*?)(/?)>')
ATTR = re.compile(r'(\w+)="([^"]*)"')
ANY = re.compile(r'<(\w+)\b([^>]*?)/?>')

def read_map(path, log):
    """game tile (x, y) -> [height, wurm, ground, cave, caveFloor]; and game tile -> (trees[], objects[], parts[])"""
    with open(path, 'rb') as f: head = f.read(4096).decode('utf-8', 'replace')
    m = re.search(r'<map\b([^>]*)>', head)
    if not m: raise SystemExit('%s: not a DeedPlanner .MAP file' % path)
    H = dict(ATTR.findall(m.group(1)))
    world = 'worldX' in H and 'worldY' in H
    wx0, wy0 = (int(H['worldX']), int(H['worldY'])) if world else (0, int(float(H.get('height', 0))))
    tiles, later = {}, {}
    cur = None; level = '0'; t0 = time.time(); n = 0
    with open(path, encoding='utf-8', errors='replace') as f:
        for line in f:
            if '<tile' in line:
                m = TILE_RE.search(line)
                if m:
                    a = dict(ATTR.findall(m.group(1)))
                    x, y = int(a['x']), int(a['y'])
                    gx, gy = wx0 + x, wy0 - y
                    rec = tiles.get((gx, gy))
                    if rec is None: rec = tiles[(gx, gy)] = [None, '', '', '', '']
                    rec[0] = int(float(a.get('height', 0)))
                    cur = (gx, gy - 1)   # DeedPlanner tile x, y holds what stands on game tile x, y - 1
                    level = '0'; n += 1
                    if n % 200000 == 0: log('  %d tiles read (%.0f s)' % (n, time.time() - t0))
                    continue
            for m in ANY.finditer(line):
                tag, a = m.group(1), dict(ATTR.findall(m.group(2)))
                if tag == 'ground':
                    rec[1] = sys.intern(a.get('wurm', '')); rec[2] = sys.intern(a.get('id', ''))
                    rec[3] = sys.intern(a.get('cave', '')); rec[4] = a.get('caveFloor', '')
                elif tag == 'level':
                    level = a.get('value', '0')
                elif cur is not None and (tag == 'object' or tag in TAG_KIND):
                    oid = a.get('id', '')
                    if oid == 'token' or not oid: continue
                    o = later.get(cur)
                    if o is None: o = later[cur] = ([], [], [])
                    if tag == 'object':
                        name, typ = obj_name(oid)
                        (o[0] if typ in ('tree', 'bush') else o[1]).append(sys.intern(name))
                    else:
                        name = part_name(tag, oid)
                        o[2].append(sys.intern(name + ('' if level == '0' else ' (floor %s)' % level)))
    for k in later:
        if k not in tiles: tiles[k] = [None, '', '', '', '']
    return H, world, tiles, later

def summarize(names):
    """['Oak tree', 'Oak tree', 'Fir tree'] -> 'Oak tree x2, Fir tree'"""
    seen = {}
    for nm in names: seen[nm] = seen.get(nm, 0) + 1
    return ', '.join(nm if c == 1 else '%s x%d' % (nm, c) for nm, c in seen.items())

# ---------- a small .xlsx writer (no extra packages): inline strings, formulas, one style set
def col(i):
    s = ''
    i += 1
    while i: i, r = divmod(i - 1, 26); s = chr(65 + r) + s
    return s

def cell(ref, v, style=0):
    st = ' s="%d"' % style if style else ''
    if v is None or v == '': return ''
    if isinstance(v, (int, float)): return '<c r="%s"%s><v>%s</v></c>' % (ref, st, v)
    if isinstance(v, str) and v.startswith('='): return '<c r="%s"%s><f>%s</f></c>' % (ref, st, escape(v[1:]))
    return '<c r="%s"%s t="inlineStr"><is><t xml:space="preserve">%s</t></is></c>' % (ref, st, escape(str(v)))

STYLES = '''<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
<fonts count="4"><font><sz val="10"/><name val="Arial"/></font><font><b/><sz val="10"/><color rgb="FFFFFFFF"/><name val="Arial"/></font>
<font><u/><sz val="10"/><color rgb="FF0563C1"/><name val="Arial"/></font><font><b/><sz val="12"/><name val="Arial"/></font></fonts>
<fills count="3"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill>
<fill><patternFill patternType="solid"><fgColor rgb="FF2F4F3F"/><bgColor indexed="64"/></patternFill></fill></fills>
<borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
<cellXfs count="5"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
<xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
<xf numFmtId="0" fontId="2" fillId="0" borderId="0" xfId="0" applyFont="1"/>
<xf numFmtId="0" fontId="3" fillId="0" borderId="0" xfId="0" applyFont="1"/>
<xf numFmtId="3" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/></cellXfs>
<cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>'''

class Sheet:
    def __init__(self, z, idx, name, widths, freeze=True):
        self.name, self.idx, self.rows, self.ncols = name, idx, 0, len(widths)
        self.f = z.open('xl/worksheets/sheet%d.xml' % idx, 'w', force_zip64=True)
        cols = ''.join('<col min="%d" max="%d" width="%s" customWidth="1"/>' % (i + 1, i + 1, w) for i, w in enumerate(widths))
        pane = '<sheetViews><sheetView workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>' if freeze else '<sheetViews><sheetView workbookViewId="0"/></sheetViews>'
        self.w('<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\n<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" '
               'xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">%s<cols>%s</cols><sheetData>' % (pane, cols))
    def w(self, s): self.f.write(s.encode('utf-8'))
    def row(self, vals, style=0, styles=None):
        self.rows += 1; r = self.rows
        self.w('<row r="%d">%s</row>' % (r, ''.join(cell(col(i) + str(r), v, (styles[i] if styles else style)) for i, v in enumerate(vals))))
    def close(self, autofilter=True):
        af = '<autoFilter ref="A1:%s%d"/>' % (col(self.ncols - 1), max(1, self.rows)) if autofilter and self.rows > 1 else ''
        self.w('</sheetData>%s</worksheet>' % af); self.f.close()

def write_xlsx(out, header, rows, summary_tiles, summary_things, info, link_on):
    tmp = out + '.part'
    sheets = []
    with zipfile.ZipFile(tmp, 'w', zipfile.ZIP_DEFLATED, compresslevel=5) as z:
        widths = [8, 8, 8, 20, 26, 34, 30, 40, 26, 10] + ([14] if link_on else [])
        # summary first, so it opens on that
        S = Sheet(z, 1, 'Summary', [34, 12, 4, 40, 12], freeze=False); sheets.append(S)
        data = []   # tile sheets come after; their names are known in advance
        nsheets = max(1, -(-len(rows) // MAX_ROWS))
        names = ['Tiles'] + ['Tiles %d' % (i + 1) for i in range(1, nsheets)]
        for t in info: S.row([t], 3 if t is info[0] else 0)
        S.row([])
        S.row(['Tile type', 'Tiles', '', 'Trees, bushes and objects (counted by the script)', 'Count'], styles=[1, 1, 0, 1, 1])
        first = S.rows + 1
        tt = sorted(summary_tiles.items(), key=lambda kv: -kv[1]); th = sorted(summary_things.items(), key=lambda kv: -kv[1])
        for i in range(max(len(tt), len(th))):
            r = S.rows + 1
            a = tt[i][0] if i < len(tt) else ''
            f = ('=' + '+'.join("COUNTIF('%s'!$D:$D,A%d)" % (nm, r) for nm in names)) if a else ''
            b, c = (th[i][0], th[i][1]) if i < len(th) else ('', '')
            S.row([a, f, '', b, c], styles=[0, 4, 0, 0, 4])
        S.close(autofilter=False)
        for k, nm in enumerate(names):
            T = Sheet(z, k + 2, nm, widths); sheets.append(T)
            T.row(header, 1)
            styles = [0] * 10 + [2]
            for vals in rows[k * MAX_ROWS:(k + 1) * MAX_ROWS]: T.row(vals, styles=styles)
            T.close()
        n = len(sheets)
        z.writestr('[Content_Types].xml', '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\n<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">'
                   '<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/>'
                   '<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>'
                   '<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>'
                   + ''.join('<Override PartName="/xl/worksheets/sheet%d.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>' % (i + 1) for i in range(n))
                   + '</Types>')
        z.writestr('_rels/.rels', '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\n<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
                   '<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>')
        z.writestr('xl/_rels/workbook.xml.rels', '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\n<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
                   + ''.join('<Relationship Id="rId%d" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet%d.xml"/>' % (i + 1, i + 1) for i in range(n))
                   + '<Relationship Id="rId%d" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/></Relationships>' % (n + 1))
        defined = ''.join('<definedName name="_xlnm._FilterDatabase" localSheetId="%d" hidden="1">\'%s\'!$A$1:$%s$%d</definedName>' % (i, s.name, col(s.ncols - 1), s.rows)
                          for i, s in enumerate(sheets) if i > 0 and s.rows > 1)
        z.writestr('xl/workbook.xml', '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\n<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" '
                   'xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>'
                   + ''.join('<sheet name="%s" sheetId="%d" r:id="rId%d"/>' % (escape(s.name), i + 1, i + 1) for i, s in enumerate(sheets))
                   + '</sheets>' + ('<definedNames>%s</definedNames>' % defined if defined else '') + '<calcPr calcId="191029" fullCalcOnLoad="1"/></workbook>')
        z.writestr('xl/styles.xml', STYLES)
    os.replace(tmp, out)

def main():
    args = sys.argv[1:]
    opt = {'out': None, 'all': False, 'only': None, 'area': None, 'link': None, 'nolink': False}
    files = []
    i = 0
    while i < len(args):
        a = args[i]
        if a == '--out': opt['out'] = args[i + 1]; i += 1
        elif a == '--all': opt['all'] = True
        elif a == '--only': opt['only'] = [w.strip().lower() for w in args[i + 1].split(',') if w.strip()]; i += 1
        elif a == '--area':   # X1,Y1,X2,Y2 or X1 Y1 X2 Y2
            if ',' in args[i + 1]: opt['area'] = [int(v) for v in args[i + 1].split(',')]; i += 1
            else: opt['area'] = [int(v) for v in args[i + 1:i + 5]]; i += 4
        elif a == '--link': opt['link'] = args[i + 1]; i += 1
        elif a == '--no-link': opt['nolink'] = True
        elif a in ('-h', '--help'): print(__doc__); return
        else: files.append(a)
        i += 1
    if not files:
        found = sorted(glob.glob(os.path.join(HERE, 'combined_*.MAP')) + glob.glob(os.path.join(HERE, 'combined_*.map')), key=os.path.getmtime)
        if not found: raise SystemExit('No .MAP given and no combined_*.MAP next to this script. Drag a .MAP onto MAP_to_Excel.bat.')
        files = [found[-1]]
    for path in files:
        log = lambda s: print(s, flush=True)
        t0 = time.time()
        log('Reading %s ...' % path)
        H, world, tiles, later = read_map(path, log)
        server = H.get('server', '')
        link = None if opt['nolink'] else (opt['link'] or LINKS.get(server.lower()))
        if not world: link = None
        A = opt['area']
        if A: x1, y1, x2, y2 = min(A[0], A[2]), min(A[1], A[3]), max(A[0], A[2]), max(A[1], A[3])
        rows, st_tiles, st_things = [], {}, {}
        for (x, y) in sorted(tiles, key=lambda k: (k[1], k[0])):
            h, wurm, ground, cave, cfl = tiles[(x, y)]
            trees, objs, parts = later.get((x, y), NONE)
            if A and not (x1 <= x <= x2 and y1 <= y <= y2): continue
            if not opt['all'] and not (trees or objs or parts or cave) and (wurm or ground) in PLAIN: continue
            tn = tile_name(wurm, ground) if (wurm or ground) else ''
            tr, ob, pa = summarize(trees), summarize(objs), summarize(parts)
            cv = tile_name(cave, '') if cave else ''
            if opt['only']:
                text = ' '.join((tn, wurm, tr, ob, pa, cv)).lower()
                if not any(w in text for w in opt['only']): continue
            vals = [x, y, h, tn, wurm or ground, tr, ob, pa, cv, int(cfl) if cfl.lstrip('-').isdigit() else '']
            if link: vals.append('=HYPERLINK("%s","%d, %d")' % (link.replace('{x}', str(x)).replace('{y}', str(y)), x, y))
            rows.append(vals)
            if tn: st_tiles[tn] = st_tiles.get(tn, 0) + 1
            for nm in list(trees) + list(objs): st_things[nm] = st_things.get(nm, 0) + 1
            for nm in parts: st_things[nm] = st_things.get(nm, 0) + 1
        header = ['X', 'Y', 'Height', 'Tile', 'Wurm tile', 'Trees & bushes', 'Other objects', 'Building parts', 'Cave tile', 'Cave floor'] + (['Map link'] if link else [])
        out = opt['out'] or os.path.splitext(path)[0] + '_tiles.xlsx'
        info = ['Tiles of %s' % os.path.basename(path),
                'Server: %s   Made: %s   Tiles listed: %d of %d' % (server or '?', time.strftime('%Y-%m-%d %H:%M'), len(rows), len(tiles)),
                ('Shown: every tile' if opt['all'] else 'Left out: plain grass, dirt, steppe, rock and sand with nothing on them (use --all to keep them)')
                + ('; only: ' + ', '.join(opt['only']) if opt['only'] else '') + ('; area %d,%d - %d,%d' % (x1, y1, x2, y2) if A else ''),
                'X, Y: game tile coordinates. Height: the tile\'s north-west corner. Use the filter arrows on the Tiles sheet (Tile, Trees & bushes ...).'
                + ('' if world else ' This file has no world position: X, Y are DeedPlanner tile numbers.')]
        log('Writing %s (%d rows) ...' % (out, len(rows)))
        write_xlsx(out, header, rows, st_tiles, st_things, info, bool(link))
        log('Saved %s: %d tiles listed in %.0f s' % (out, len(rows), time.time() - t0))

if __name__ == '__main__':
    main()
