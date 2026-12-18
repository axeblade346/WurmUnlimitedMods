Sermon Style 0.2 - by Axeblade (axeblade346 on the Sklotopolis forums)

Makes Sklotopolis' sermon tracker easier to read. Client side only: the server gets exactly the same
answers (Join, View Sermon History, Close) as before; only how things are drawn changes.

Sermon tracker window (the church's slot list)
  - your name and your alts in their own colours, "-- Empty --" slots dimmed
  - buttons drawn like the Live map options window's (the main menu button of your GUI skin)
Sermon History window
  - date column dimmed, your name and alts in their colours
  - the gain on a colour scale: low, medium, high (limits and colours in the settings)
Sermon chat tab (lines from the server; you cannot type there)
  - each line in several colours: the <Sermon Tracker> tag, player names (you and alts in your colours),
    times, and the faith gained on the same scale as the history
  - the gain rounded (0.20000076 shows as 0.20)
  - your own text colour instead of the server's green, and read lines are not dimmed
Font
  - any font installed on Windows, its size and bold, for the Sermon tab and the two sermon windows only

Settings: mods\sermonstyle.properties (comments explain each line). After a change, type
  sermonstyle reload
in the console (F1). "sermonstyle" alone says who the mod thinks you are.

Install: close the game, copy sermonstyle.properties and the sermonstyle folder into WurmLauncher\mods.
Uninstall: delete them again.

Changes in 0.2: button text readable (dark on the button, greyed Join no longer dark on dark; colours in
the settings); the column headers keep the game's look; Sermon History colours work (Sklo's history is a
table of labels, not a list); window saving (dumpBml) is off by default.
If a part cannot be added, client.log has a "Sermon Style: could not add ..." line and only that part
does nothing.
