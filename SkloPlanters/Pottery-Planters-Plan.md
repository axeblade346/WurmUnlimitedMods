# Pottery planters showing a sack or "?" on Sklotopolis

## Why it happens
A pottery planter with something growing in it is item 1162. The server builds its model name as

`model.planter.<plant name without spaces>.<age>`   (age 0 to 6)

e.g. `model.planter.nettles.3`, `model.planter.cocoabean.0`, `model.planter.redmushroom.5`.
(Server code: `Item.getModelName()`, the `templateId == 1162` branch.)

The client looks the name up in mappings.txt, dropping the last part each time it finds nothing
(`model.planter.nettles.3` -> `model.planter.nettles` -> `model.planter` -> ...). The base game only
maps the 14 vanilla herbs and spices (`model.planter.basil` ... `model.planter.turmeric`), all with one
model for every age. Sklo's server packs (checked all 24 jars in WurmLauncher\packs) add nothing under
`model.planter.`, so mushroom, woad, cocoa bean and nettle planters end up with no model: the sack /
"?" fallback.

**Fix: a userpack with a mappings.txt entry per plant.** No Java mod is needed.

## Step 1: placeholder pack (replaced by 0.2 with real models)
`SkloPlanters.jar` (only a mappings.txt) points the new plants at the game's own planters:
nettles -> mint planter, woad -> fennel planter (yellow flowers), cocoa bean -> ginger planter,
all mushrooms -> plain fired pot. Install: put it in `WurmLauncher\userpacks` with the client closed.

## Step 2: the full list (Wurm Unlimited on Sklo)
Wurmpedia's pottery planter page (Wurm Online) lists the 14 herbs/spices plus woad, green coffee beans,
tea seeds and cacao beans. Coffee and tea do not exist in Unlimited. Sklo adds mushrooms and nettles.
The 14 herbs/spices already have game models. Missing, so needed in the pack:

| Mapping key | Plant (WU template) | Plant part (game model) |
|---|---|---|
| `model.planter.woad` | woad (440) | `resources/woad.wom` stood upright, 3 stems |
| `model.planter.cocoabean` | cocoa bean (1155) (WO: cacao beans) | `resources/sprout.wom` upright, 2 seedlings, seed half buried |
| `model.planter.nettles` | nettles (365), Sklo | `resources/parsley.wom` (the game's nettles item model) upright, 3 crossed |
| `model.planter.blackmushroom` | black mushroom (247), Sklo | `blackMushroom.wom` x3 |
| `model.planter.redmushroom` | red mushroom (251), Sklo | `redMushroom1.wom` x3 |
| `model.planter.yellowmushroom` | yellow mushroom (249), Sklo | `yellowMushroom1.wom` x3 |
| `model.planter.brownmushroom` | brown mushroom (248), Sklo | `brownMushroom1.wom` x3 |
| `model.planter.bluemushroom` | blue mushroom (250), Sklo | `blueMushroom1.wom` x3 |
| `model.planter.greenmushroom` | green mushroom (246), Sklo | `greenMushroom.wom` x3 |

All 9 are made (25 Dec 2026, pack 0.2) and are in the jar as `models/<name>Planter.wom`; preview:
`SkloPlanters-all9-preview.png`. Tested in game.

Optional age keys, e.g. `model.planter.nettles.0`, `.1` (young), `.6` (wilted).
Ages: 0 = 0, 1 = under 5, 2 = under 10, 3 = under 65, 4 = under 75, 5 = under 95, 6 = 95+.

### How they are built (repeatable)
Every model = the game's basil planter with the herb cards removed (pot + soil, `planters.dds`,
material planterMat) + copies of the game's own item model standing in the soil (its own texture and
material). Two meshes: `planterPotMesh` and `<name>Mesh`.
1. `planters.json` holds the style: per plant the source model, whether to stand it upright, and the
   copies as [size, turn, x, z], plus how deep it sinks into the soil.
2. `python build_planters.py "<your graphics_obj folder>" out` writes the .obj/.mtl files.
3. `python wom_tool.py obj2wom out\<name>Planter.obj -o <name>Planter.wom` (Axeblade's converter).
4. The .wom files go in the jar under `models/`; `mappings.txt` points the materials at the game's
   textures with `~graphics.jar/...`, so no game textures are copied. If the game shows the red/white
   missing-texture image, copy the .dds files into the jar beside the models instead.

### Animations
None to carry over. The planters checked (basil, mint, FlowerpotClay and the marble flower planter
`marblePlanter.wom`) have 0 joints, and the game's mappings.txt has no animation entry for any
planter, herb, flower or mushroom. The sway of flowers on grass tiles
is drawn by the terrain/grass renderer, not by a model animation, so a .wom cannot use it. Animated
plants are a later Wurm Online addition.

### Starting points
- Vanilla planters as .obj: `graphics_obj\cooking\Planters\` (the game's models exported as .obj)
  (basilPlanter.obj etc., pot = FlowerpotClay.obj, all share the `planters.dds` atlas; pottery look
  uses `flowerpot_burned.dds`). Keep the same pot size and origin so they sit right on planter racks.
- Plant parts to reuse: nettles item model is `resources/parsley.wom`, woad is `resources/woad.wom`,
  cocoa bean `cooking/Produce/Seeds.wom`, mushrooms `commodities/mushrooms/<colour>Mushroom1.wom`.
- One of the server packs in WurmLauncher\packs has mushroom farm-box models (shroom-*-wood-ripe.wom); not ours to reuse.
