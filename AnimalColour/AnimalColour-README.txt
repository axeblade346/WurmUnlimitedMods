Animal Colour 0.1.3 - client mod for Wurm Unlimited, by Axeblade
=================================================================

What it does
------------
- Colours animals on your screen with the game's own creature paint.
  * An animal whose name holds a colour gets that colour:  Aged fat hell horse 'Micheal FF0000 0'  is red.
  * Any other animal gets a colour worked out from its creature id.
  Both come out the same on every client that has this mod.
- Right-click an animal > Animal Colour MOD > Modify
  * suggests a name and colour (worked out from the creature id, the same for everybody); change them as you like:
    type #HEX_Colour, HEX_Colour or R,G,B, or press a colour button (Red, Pink, Orange, Yellow, Green, Teal, Blue,
    Purple, White, Grey, Brown, Black). "Suggest" puts the suggestion back.
  * Accept: the mod examines the animal for you. The trait line of that examine is kept out of the Event tab and
    turned into a trait number (how many traits show depends on your Animal Husbandry, as with a normal examine).
  * Then it opens the game's Manage Animal window, puts  Name HEX_Colour traitNumber  in the name box, presses
    Apply Changes (nothing else in that window changes) and closes it. The Event tab says how it went.
  * The server keeps 19 characters of an animal's name, so a long name is shortened to fit.
  * The game only lets the mayor of the deed rename an animal, and only once it is branded to that deed. A GM can
    rename any animal. If the rename doesn't work, the colour shows only for you until you log out.
- Mouse-over an animal with a trait number in its name: its traits are listed (+ good, - bad).
- Only the body is coloured: saddle, bridle, bags, barding, shoes, a hell horse's lava and helmets stay as they are.
  A troll's club gets a 2nd colour (the opposite colour, or one you pick).
- Creatures that the server colours (dyed, GM, server mods such as SkloGraphics) keep the server's colour.
  Raging and other conditions keep their own tint (can be switched off).
- Test mode: every creature in view gets one test colour.
- Unicorn barding: the mod has a unicorn model with the horse's cloth, leather and chain barding. A unicorn wearing
  barding shows it; the options window can show barding on every unicorn (your screen only - a normal server
  doesn't let unicorns wear barding).

Not coloured: players, people and guards (model names with humanoid.human), the GM avatar, items.

Settings
--------
Options menu > "Animal Colour options", right-click an animal > Animal Colour MOD > Options, or console:
  animalcolour gui                         the options window
  animalcolour on | off                    colours on or off
  animalcolour test on | off | FF00FF      test mode (a colour also switches it on)
  animalcolour refresh                     colour every creature in view again
All settings are also in mods\animalcolour.properties (explained in that file).

Trait number
------------
One bit per trait (add them up):
     1 Bred in captivity            4096 Very unmotivated
     2 Fights fiercely              8192 Unusually strong willed
     4 Fleeter movement            16384 Some illness
     8 Tough bugger                32768 Constantly hungry
    16 Strong body                 65536 Feeble and unhealthy
    32 Lightning movement         131072 Unusually strong and healthy
    64 Carries more than average  262144 Spark in its eyes
   128 Very strong leg muscles    524288 Corrupted
   256 Keen senses               1048576 Mark of the rift
   512 Malformed hindlegs        2097152 Mark of a traitor
  1024 Legs of different length  4194304 Mark of Valrei
  2048 Overly aggressive
e.g. 21 = 1 + 4 + 16 = bred in captivity, fleeter movement, strong body.

Files
-----
mods\animalcolour.properties          settings
mods\animalcolour\animalcolour.jar    the mod
mods\animalcolour\unicorn-barding.jar unicorn model with barding (from the game's own Unicorn.wom and Horse_main.wom)
mods\animalcolour\animalcolour.log    what the mod did (hooks, renames)

Uses only the game's own paint, models, animations and textures. No server mod needed.
Source: the source folder in the release zip (build.sh builds the jar; tools\make_unicorn_pack.py the unicorn model).
