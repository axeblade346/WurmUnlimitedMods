# Guard Gear 0.1 - home server test plan

Character: your GM test character (the only profile with guardgear=true). Pick it in the launcher, accept the Mod Profiles restart.
Server: local Wurm Unlimited server (WurmServerLauncher), Creative or Adventure world.

## 1. Make your GM test character a GM (once)
- Server launcher, tab "Players": give your GM test character power 5 (ArchGM / implementor). Relog to get the ebony wand.
- If no wand: `#give 176 99 1` spawns an ebony wand (QL 99) in your inventory.
- Handy binds: `bind <key> gmtool` (GM tool on hover), `bind <key> mutetool`.

## 2. Get a guard tower and guards
- Activate the ebony wand, right-click a ground tile -> Specials -> Create: create a guard tower for each kingdom to test
  (Freedom, Jenn-Kellon, Mol Rehan, HotS) and place it. (To check: whether a created tower spawns guards straight
  away or needs to be finished/planned first; as on Sklotopolis, guards can take a few minutes to appear.)
- Wand -> right-click your wand -> Creatures -> Change Kingdoms, if a kingdom tower needs a character of that kingdom.
- Wand -> right-click ground -> Specials -> Summon, for spawning creatures (trolls for comparison).

## 3. Gear to give the guards
- Spawn with the wand (Specials -> Create) or `#give <item template id> <ql> 1`:
  cloth, leather, studded leather, chain, plate set pieces; a helmet of each kind (open helm, great helm, basinet,
  chain coif, a hat); a face mask; a shield; a one-handed and a two-handed weapon; a cape; kingdom tabards.
- Give one guard nothing (must keep the normal guard look).

## 4. What to check
1. Guards with gear switch to the player body and wear it; guards without gear look normal.
2. Each guard's face, hair, skin and eyes; male guards have beards. Relog: the same guard keeps the same face.
3. Kingdom groups: Freedom guards all skin 1, Jenn-Kellon 4, Mol Rehan 5, HotS 3 (lightest, HotS skin set).
   Skin order assumed 3 lightest, 2, 1, 4, 5, 6, 7 darkest - say if it looks wrong.
4. Helmets: great helm / basinet hide the whole head, the plumed open helm hides the lower face and beard,
   hats keep the hair, other helmets hide only the hair.
5. Player animations (walking, attacking), name tag, selecting the guard, examining it.
6. A guard killed: corpse keeps the normal guard corpse / body bag look.
7. Console `guardgear` (known / dressed counts), and mods\guardgear\guardgear.log.

## Results so far (13-14 Dec 2026, home server)
Working: chain, plate, leather (blue dye), studded leather (supreme, pink dye), dragon scale (red dye),
black squire wool cap, gold breastplate, rare adamantine open helm (rare shine, red dye 255,0,0), renamed items,
huge axe, shields, short and medium bow (drawn in the left hand like on players), tabard switch, text colour.
Glimmersteel great helm: drawn as the default great helm (the game has no glimmersteel great helm texture).
Royal robes: no-drop item, can't be given to a guard.
Server limit: a shield put on a guard's arm is not sent to watching players until the guard is sent again
(relog, or walk out of range and back). A shield in the hand or a weapon is sent straight away.

## Recheck after update 0.3
1. Give a chain jacket to a guard that has walked from its first spot: it must stay where it is (no jump).
2. Take items off one by one (GM): each disappears; the last one puts the guard back to the normal guard look
   and its text goes away.
3. Huge axe + both gauntlets together; take the axe off: the gauntlet stays.
4. Sword of Magranon in a guard's hand.
5. Chain coif + tabard: the tabard now over the coif's lower part (only on guards, not on players).
6. Text: about 3x bigger, just above the helmet, seen up to 80 m (20 tiles). Text size in the window.
7. Shield: first relog after giving it, then check it shows.

## Results 14 Dec 2026 (0.4, home server)
Working: unequip and re-equip (no more jumping), last item off puts the guard back to the guard look,
two one-handed weapons, Sword of Magranon, mixing sets, chain coif + tabard (small cut-off at the neck is the
game's own, players have it too), corpses (keep the guard corpse with its gear; for a moment the dying guard falls
as the player model), custom guard names.
Kingdoms: Jenn-Kellon (green tabard), Freedom (blue anchor tabard, ".free." model), Mol Rehan (red and yellow),
HotS (purple, pale skin, black or white hair) all confirmed. Screenshots in screenshots\.
GM exec at 1500 ms: full sets, no dropped lines.
Not working in 0.4: text above guards (0.5 logs more to find out why), guard turns when dressed or undressed
(fixed in 0.5, not yet tested).
Game, not the mod: plate pants given to a guard already wearing chain pants vanished (not worn, not in any inventory).

How to get guards of another kingdom (home server):
- New tower: #give 638 (Freedom) / 528 (Mol Rehan) / 430 (HotS) 99 1, drop it, wand Set data -> Auxdata 4 / 2 / 3
  straight away. Changing Auxdata on an existing tower does not work: it keeps bringing back its own old guards.
- Quicker: change your own kingdom, then wand Special -> Summon (e.g. "Isles tower guard"). A summoned human gets
  the summoner's kingdom. Summoned guards have no tower (no patrol), fine for looks.
- Get around: console "flight" (flies where you look), or wand Special -> Set teleport marker, then right-click the
  wand itself -> Teleport. Tower descriptions show "X guards out of a max of Y" to GMs only.

## Results 14 Dec 2026 afternoon (0.5)
- Turning fix and shield after relog: shields show after a relog or leaving range and coming back (server limit).
  A shield given alone keeps the normal guard look until another item arrives.
- Animations fine for dressed and normal guards. Guards fight with the right-hand weapon, block with shields, never
  shield bash. Kicks and slaps happen on all guards (extra attacks, like players).
- Weapons are really used (renamed guards in the combat log): 'Halberd' cuts deadly hard, 'Axe and small shiel'
  cuts extremely hard, 'maul' mauls extremely hard, 'normal' (no weapon) only hits. GM renames are cut at 19 letters.
- Bows: players can't give a guard a quiver (no back slot; a GM can put one in its inventory). With or without a
  quiver, guards never shoot: they walk up and fight in melee. Bows on guards are only for looks.
- Calling guards: only a tower of your own kingdom answers, even for a GM; you must be visible, vulnerable and have
  a target ("guards!" has a short cooldown). Summoned guards without a tower never answer: use tower guards for
  behaviour tests. Guards can be made to attack other-kingdom guards, but don't do it by themselves on a non-PvP server.
- Text above guards: 0.5 log showed correct screen positions, but the mod's bigger font never drew. 0.6 goes back
  to the game's normal font (size setting unused for now). HotS skin changed from 3 to 2.
- GM exec 1.0: a second set started while one ran reset the pause and one line was dropped (plate leggings).
  Fixed in 1.1: sets queue one after another with the same pause.

## Recheck after 0.6 / GM exec 1.1
1. "Guard" text above guards (game's normal font, 1.95 m). PASSED 14 Dec 17:47.
2. HotS guards' skin (now 2).
3. gmexec gg-plate.txt then straight away gmexec gg-chain.txt: all 11 plate + 9 chain pieces, then
   "gg-plate.txt + gg-chain.txt finished".

## Still to test
- Bow + shield (should not be allowed: two-handed).
- Male and female guards with helmets that hide the face (great helm, basinet) and hats that show the hair.
- Exec sets: copy exec\gg-*.txt to PlayerFiles\configs\default and try "exec gg-chain.txt".

## References (saved in memory)
- https://steamcommunity.com/sharedfiles/filedetails/?id=539179002 (Steam guide: server commands)
- https://forum.wurmonline.com/index.php?/topic/133761-cm-gm-sorted-commands-list/ (CM/GM commands by topic)
- https://forum.wurmonline.com/index.php?/topic/132225-jbergs-quick-start-guidecheat-sheet-to-being-an-archgm/ (wand use)
- https://forum.wurmonline.com/index.php?/topic/151941-tip-collection-for-gms/ (general GM tips)
