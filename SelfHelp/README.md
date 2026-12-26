# Self Help 1.0.10

Client mod for Wurm Unlimited, made for [Sklotopolis](https://sklotopolis.com): type `/sh <keyword>` in chat for a short
answer from the Self Help sheet that staff keep up to date, or `/sh list` to see every keyword. `/sh` opens the Self Help
window. When the sheet has no answer it opens the right Wurmpedia page, and it also fixes the game's own "Find on
Wurmpedia" links.

![The Self Help window in the game, showing the answer for Prayer charm](screenshots/window.png)

*The Self Help window in the game, with the answer for "prayer charm". Lines that only staff see are cut out.*

![The answer to /sh prayer charm in the Self Help chat tab](screenshots/chat-answer.png)

*The same answer in chat, from `/sh prayer charm`.*

![The keywords in the Self Help chat tab, one line per category](screenshots/keyword-list.png)

*Every keyword, from `/sh list`. Staff keep adding to the sheet, so your list may be longer.*

The pictures show version 1.0.9. In 1.0.10 the status under the search box is on two lines, so it shows in full, and the stray
"]" in the search box is gone.

New since 1.0.7:

- Type `list` or `menu` in the window to see every keyword, grouped by category. Click a keyword to open it.
- Mistyped words get a suggestion: `/sh paryer chatm` answers "Did you mean: Prayer charm?". You can click it in the window.

![Mockup of the Self Help window, chat answers, staff mode, Wurmpedia look-ups and colours](screenshots/mockup.png)

*A mockup from before the mod was built: the window, the chat answers, staff mode, the Wurmpedia look-ups and the colours.*
The finished mod differs from it in a few ways:

- Topics and links are buttons under the text, not words you click.
- In staff mode the window shows the lines for CA Help to copy and paste. The "Send to CA Help" buttons are off by default.
- `/sh list` and the Sheet button were added later, so they aren't in the mockup.

Full description: [selfhelp-README.txt](selfhelp-README.txt). Settings: [mods/selfhelp.properties](mods/selfhelp.properties).
Credits: [CREDITS.txt](CREDITS.txt).

**Download:** [SelfHelp-1.0.10.zip](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/SelfHelp-1.0.10/SelfHelp-1.0.10.zip). Copy the zip's `mods` folder into `WurmLauncher` (game closed).
Needs [Ago's client mod loader](https://github.com/ago1024/WurmClientModLauncher).

**Licence:** [MIT](../LICENSE). Use the code in your own mods; just credit all the makers and note that their code is under the MIT licence.
