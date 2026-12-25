Action Fix 1.0.0 - client mod for Wurm Unlimited, by Axeblade
Lets bdew's action mod start when Wurm HUD Remastered is installed.

Why: Remastered's Keybinder makes the game load its action list early. bdew's action mod then stops with
"PlayerAction class is frozen" and its "act" console command and act key binds do nothing.
With this mod "act" works again. "act_show on" (action numbers in menus) still shows no numbers.

Install: copy the mods folder into WurmLauncher. Off: rename mods\actionfix.properties to actionfix.properties_disabled.
Not needed without Remastered, or with Remastered's Keybinder module switched off; it then does nothing.
No code from bdew's mod or from Remastered is used or changed.

Needs bdew's action mod (https://github.com/bdew-wurm/action) and Wurm HUD Remastered by chamomilo
(https://github.com/chamomilo/wurm-hud-remastered). Neither is included: get them from their makers.

Licence: MIT. You may use the code in your own mods: credit all the makers and say their code is under the MIT
licence (keep the licence text with it). Code: https://github.com/axeblade346/WurmUnlimitedMods
