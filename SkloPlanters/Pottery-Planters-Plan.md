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

## Step 1: placeholder pack (done, ready to test)
`SkloPlanters.jar` (only a mappings.txt) points the new plants at the game's own planters:
nettles -> mint planter, woad -> fennel planter (yellow flowers), cocoa bean -> ginger planter,
all mushrooms -> plain fired pot. Install: put it in `WurmLauncher\userpacks` with the client closed.

## Step 2: the full list (Wurm Unlimited on Sklo)
Wurmpedia's pottery planter page (Wurm Online) lists the 14 herbs/spices plus woad, green coffee beans,
tea seeds and cacao beans. Coffee and tea do not exist in Unlimited. Sklo adds mushrooms and nettles.
The 14 herbs/spices already have game models. Missing, so needed in the pack:

| Mapping key | Plant (WU template) | Model |
|---|---|---|
| `model.planter.woad` | woad (440) | to make (placeholder: fennel planter) |
| `model.planter.cocoabean` | cocoa bean (1155) (WO: cacao beans) | to make (placeholder: ginger planter) |
| `model.planter.nettles` | nettles (365), Sklo | to make (placeholder: mint planter) |
| `model.planter.blackmushroom` | black mushroom (247), Sklo | **done: models/blackMushroomPlanter.wom** |
| `model.planter.redmushroom` | red mushroom (251), Sklo | to make (placeholder: fired pot) |
| `model.planter.yellowmushroom` | yellow mushroom (249), Sklo | to make |
| `model.planter.brownmushroom` | brown mushroom (248), Sklo | to make |
| `model.planter.bluemushroom` | blue mushroom (250), Sklo | to make |
| `model.planter.greenmushroom` | green mushroom (246), Sklo | to make |

Optional age keys, e.g. `model.planter.nettles.0`, `.1` (young), `.6` (wilted).
Ages: 0 = 0, 1 = under 5, 2 = under 10, 3 = under 65, 4 = under 75, 5 = under 95, 6 = 95+.

### Black mushroom planter (test model)
Built from the game's basil planter with the herb cards removed (pot + soil, `planters.dds`) and three
game black mushrooms (sizes 1.0, 0.72, 0.6, turned) standing in the soil (`black_mushroom.dds`).
Two meshes: `planterPotMesh` (planterMat) and `blackMushroomMesh` (shroomMat1). Converted with
Axeblade's wom_tool.py obj2wom; round-trip checked. The pack does not copy the game textures: the
mapping points both materials at `~graphics.jar/...`. If the game shows the red/white missing
texture, put the two .dds files next to the .wom in the jar instead.
`build_planter.py <planter.womdata.json> <plant.womdata.json> <out.obj> <name>` builds the others
the same way from any game plant model.

### Animations
None to carry over. The planters checked (basil, mint, FlowerpotClay and the marble flower planter
`marblePlanter.wom`) have 0 joints, and the game's mappings.txt has no animation entry for any
planter, herb, flower or mushroom. The sway of flowers on grass tiles
is drawn by the terrain/grass renderer, not by a model animation, so a .wom cannot use it. Animated
plants are a later Wurm Online addition.

### Starting points
- Vanilla planters as .obj: `D:\WORKSPACE\WurmJars\graphics_obj\cooking\Planters\`
  (basilPlanter.obj etc., pot = FlowerpotClay.obj, all share the `planters.dds` atlas; pottery look
  uses `flowerpot_burned.dds`). Keep the same pot size and origin so they sit right on planter racks.
- Plant parts to reuse: nettles item model is `resources/parsley.wom`, woad is `resources/woad.wom`,
  cocoa bean `cooking/Produce/Seeds.wom`, mushrooms `commodities/mushrooms/<colour>Mushroom1.wom`.
- One of the server packs in WurmLauncher\packs has mushroom farm-box models (shroom-*-wood-ripe.wom); not ours to reuse.

## Open questions
- Magic mushroom is from a mod not on Sklo (user, 18 Dec), so it is left out.
