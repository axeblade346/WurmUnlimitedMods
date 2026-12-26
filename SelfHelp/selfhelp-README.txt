Self Help 1.0.10 - a client mod for Wurm Unlimited
by Axeblade (axeblade346 on the Sklotopolis forums)

What it does
- /sh <keyword> or /selfhelp <keyword> : a short answer in the "Self Help" chat tab, from the Self Help sheet
  that staff keep up to date (a Google Sheet). No answer : the right Wurmpedia page instead.
- /sh : opens or closes the Self Help window (also in the Options menu). Type a word, press Enter or Search.
  Buttons under the text : See also topics, up to 4 web links (Link 1 to Link 4 on the sheet), Wurmpedia, and for helpers Send to CA Help.
- Spelling mistakes get a suggestion: /sh paryer chatm -> "Did you mean: Prayer charm?" (window search too).
- /sh list or /sh menu : lists every keyword players can see, one line per category.
  In the window, type list or menu to see them all; click a keyword to open it.
- /sh refresh (or the Refresh button) : checks the sheet now and downloads it if it changed.
- /sh wiki <name> : opens the Wurmpedia page for a name.  /sh status : which sheet version you have.
- /sh sheet (or the Sheet button) : opens the Self Help sheet in your web browser.
- /help : the /sh lines are added after the server's own list.
- Console (F1) : the same with sh or selfhelp, e.g. "sh prayer charm", "selfhelp refresh".
- The window starts closed and remembers whether it was open when you logged out, like the game's windows.

The sheet and the local copy
- The sheet is checked once after you log in. When it changed, the new copy is saved in mods/selfhelp/sheet.
  When the sheet cannot be reached, the local copy is used.
- Tabs : Info (version, who updated it), Entries (one row per topic), Wiki names (fixes for wiki look-ups),
  Helpers (CAs and staff) and Trusted (Trusted players [TP]). Row 2 of each tab is help text and is skipped.
- Staff : the sheet's address is the sheetUrl setting in selfhelp.properties, so it can move to Sklo's own
  web site later (any address with {tab} in it, giving CSV files).

Wiki fixes
- The game sends names like "Item:Altar_gold" to Wurmpedia's search, and most of those pages do not exist.
  The mod opens the real page instead (Gold altar, Large anvil, Metal lumps ...): first the sheet's Wiki names
  tab, then it asks Wurmpedia which spelling exists. Answers are remembered in mods/selfhelp/wiki-cache.properties
  (/sh wikiclear forgets them).

CA Help mode
- For names on the sheet's Helpers tab (staff), or on its Trusted tab, who also have the CA HELP chat tab open.
- Trusted players [TP] are normal players, NOT staff: retired staff or players the staff trust to help when no
  staff are on. Staff add them to the Trusted tab (Name, Added by, Notes).
- For testing: caTest=true and caTestNames=<your character> in selfhelp.properties lets those characters use it
  without being on the Helpers tab. Set caTest=false to turn it off.
- The window shows the answer as lines for CA Help (summary, Get, Use, Cannot, each of up to 4 links), each cut at a
  space before 200 letters, so you can copy and paste them one by one.
  Each line starts with [SELFHELP] and its number, e.g. "[SELFHELP] 1/8 Prayer charm: ..." (caPrefix setting).
- Sending them for you (Send to CA Help buttons, /sh ca <keyword>) is off by default (caSend=false), because in
  testing the lines did not reach CA Help. caSend=true turns it back on, 2 seconds between lines.
- Everything sent to chat is turned into plain characters (Wurm chat drops long dashes and curly quotes).

Settings : mods/selfhelp.properties (colours as #HEX_Colour, HEX_Colour or R,G,B).
Needs Ago's client mod launcher.

Licence: MIT. You may use the code in your own mods: credit all the makers and say their code is under the MIT
licence (keep the licence text with it). Code: https://github.com/axeblade346/WurmUnlimitedMods
