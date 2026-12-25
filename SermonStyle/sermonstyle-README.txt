Sermon Style 0.7 - by Axeblade (axeblade346 on the Sklotopolis forums)

Makes the sermon tracker easier to read. Client side only: the server gets exactly the same answers as before.
Needs BML Style 1.4 or newer (mods\bmlstyle).

Sermon tracker window: your name and alts in their own colours, empty slots dimmed, buttons with the main
  menu button face; Join with a green border, Withdraw with a red one, buttons you cannot press red with grey text.
Sermon History: dates dimmed, your name and alts in their colours, gains from green (highest in the list)
  to red (lowest).
Sermon Warning!: "It is your turn to sermon!" in a warning colour, Ok with a green border.
Sermon chat tab: the tracker tag, names, times and faith gained in colours, gains rounded, no more flat
  green, read lines not dimmed.
Event tab: "Sermon ready!" for you or an alt in red; "You clear your throat" red and the rest green; god lines
  ("<god> is mighty pleased with you!") with the god's name in its own colour and the rest green, for any god.
Live timers: the times in the tracker count down while the window is open (liveTimers).
Quiet refresh: while the tracker is open it is read again every 120 seconds in the same window, without a pop-up
  (quietRefresh, refreshSeconds).

Settings: mods\sermonstyle.properties. After a change, type  bmlstyle reload  in the console (F1).
Install: close the game, copy sermonstyle.properties and the sermonstyle folder into WurmLauncher\mods
  (and BML Style: bmlstyle.properties and the bmlstyle folder).

Changes in 0.7: quiet refresh of the open tracker, in the same window.
Changes in 0.6: live timers; a colour for each god (godColours); dark text colours are made lighter, so all text
  stays readable. The font settings are gone.
Changes in 0.5: other players use their Player groups colours (the Player Groups mod) in the tracker, history and
Sermon tab; your own name and alts keep theirs. The tracker gets a "Player groups" button.
Changes in 0.4: now built on BML Style; Sermon tab colours work (the tab's real name is ":Sermon"); gains run
  from green to red over the history's own range; Sermon Warning! window; Event tab colours.
Changes in 0.3: buttons you cannot press red with grey text; Join green border, Withdraw red border.
Changes in 0.2: readable button text; column headers keep the game's look; Sermon History colours.

Licence: MIT. You may use the code in your own mods: credit all the makers and say their code is under the MIT
licence (keep the licence text with it). Code: https://github.com/axeblade346/WurmUnlimitedMods
