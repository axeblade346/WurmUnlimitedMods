Guard Gear test sets for the console's exec command - by Axeblade

Each file gives your GM character one set of test items with #give (item id, quality 50, amount).
Copy the gg-*.txt files to WurmLauncher\PlayerFiles\configs\default (next to staff.txt), then in the console:
  exec gg-chain.txt     chain set (jacket, hose, 2 sleeves, 2 gauntlets, 2 boots, coif)
  exec gg-plate.txt     plate set with a great helm
  exec gg-studded.txt   studded leather set
  exec gg-cloth.txt     cloth set with a hood
  exec gg-weapons.txt   long sword, short sword, medium axe, two-handed sword, huge axe, medium maul, halberd
  exec gg-shields.txt   all five shields
  exec gg-archery.txt   short, medium and long bow, 2 quivers, 41 war arrows, 41 hunting arrows, 6 bowstrings (99ql)
A line "say #give ..." types the command into chat the same way as your staff.txt does with /tell.
Untested: if nothing is made, the #give lines may need to be typed in the Local tab (the say line uses the open tab).
#give always makes the item's default material; for another metal, a colour or a rarity use the wand's Create window.
Bind one to a key if you like, e.g. in the console: bind Shift+F3 "exec gg-chain.txt"
