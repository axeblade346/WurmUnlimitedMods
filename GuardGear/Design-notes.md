# Guard Gear (client mod) - design notes

Status: planned. Build and test on a home server only (Sklotopolis staff asked not to test on the live server yet;
SkloGraphics will soon show more gear on players - check for overlap before release).

## Decisions (Axeblade, 13 Dec 2026)
- Applies to: tower guards and kingdom guards. Not spirit templars (deed guards, ghost look, can't be equipped).
- Guard with no gear: keep the default guard model and look.
- Guard with gear: drawn with the player body, dressed from the gear the server sends.
  Random per guard, matching the guard's sex: face, hair, hair colour, skin, eyes, eye colour;
  males also a random beard and beard colour.
  Nothing is written to a file. A new look after the guard unloads and reloads is fine (Axeblade).
  Decided: the look is worked out from the guard's id (Axeblade confirmed), so the same guard keeps its
  look after reloading, with nothing stored.
- Kingdom tabards: Axeblade will test them on guards on the home server.
- Guard groups: guards of the same kingdom tower should look alike (e.g. all Freedom guards one skin tone, HotS
  guards light). The group comes from the kingdom in the guard's model name, so a tower of another kingdom gets
  that kingdom's look whoever placed it (Sklo sells other kingdoms' towers; some servers let Freedom players
  graft any kingdom's tower). Set per group in guardgear.properties: skin.<group> (1-7) and hair.<group> (list).
  Skin textures, light to dark: 3, 2, 1, 4, 5, 6, 7. The game itself uses a pale HotS skin set for HotS.
- Player made kingdoms (PMKs): in the Wurm Unlimited files guard models exist only for the four base kingdoms
  (guard.tower.male/female.free/jenn/molr/hots, plus the Jenn-Kellon kingdom guards guardTough/guardable/
  guardbrutal/guarddecent/guardlenient). No PMK has its own guard model or tabard, so a PMK guard is expected to
  use its base kingdom's model and look. If a server adds its own model names (a server pack), the mod uses the
  last part of the name as the group: it can be given its own skin.<group> / hair.<group> lines, otherwise its
  guards get random skin and hair colours. Sklotopolis sells only the 4 base towers, so no issue there.
- On Sklotopolis (PvE) every tower guard is friendly to Freedom players; this does not affect the look.
- Gear can only be taken off a guard after it dies (wiki). The corpse keeping the normal guard corpse or body bag
  look is fine. The corpse is an item, not a creature, so the mod never changes it.

## Findings from the guard test (13 Dec 2026, live server, read only)
- The server sends every guard's worn and held gear to nearby clients through the "worn item" message
  (client: ServerConnectionListenerClass.addClothing / removeClothing): when the guard comes into view and
  live when gear changes. No window needs to be open. Slot 8 = right-hand held item.
- The normal client ignores it for guards: they are CreatureCellRenderable, gear is only applied to
  PlayerCellRenderable (player bodies).
- Guard model (npc/guards/towerGuard_freedom_*_01.wom) is one baked mesh; same bone names as the player
  model (player/Male_1_04.wom, female_1_04.wom), so very likely the same skeleton.
- Player model holds every armour piece as a switchable part (torso00-09, legs, UA/LA, hand, foot, tabard,
  cape, hood, chaincoif ...); PlayerArmorBuilder picks them using player/armor.xml.

## What helmets hide (graphics/player/armor.xml, <helmets>)
- By default a helmet hides the hair.
- `<showHair/>` keeps the hair (hats): goblin war bonnet, witch hat, leather hat4, wool hat2/hat4 (all colours).
- `<removeMask/>` also hides the lower face / beard: plumed open helm (openhelmplumedhunt).
- `<removeHead/>` + `<removeMask/>` hide the whole head and face: basinet, great helm, great helm horned of gold,
  great helm wolf.
- No flag (hides hair only): chain coif (all metals), cotton/blue cotton hat, troll king hat.
- In code these are ArmorMeshData boolean1/2/3 (PlayerArmorBuilder.getArmorMeshDataBoolean1-3).

## Face masks
- Masks are head items with their own models (graphics/player/facemasks, mapped as model.armour.head.mask.*:
  blank paper (male/female equipped versions), unfinished, troll, returner (leather), skull (bone) ...).
- They are not in armor.xml, so no hide flags there; on players they go in the face slot.
- Not known yet whether guards accept masks: test on the home server. If they do, they come through the same
  "worn item" message as other gear.

## Still to look up when building
- How the client builds a player's face/hair/beard/colours (the appearance data sent with a player) so a guard
  can be given random values the same way.
- Where hair, face and beard models live: graphics/player/hair, facemasks, helms, textures.
