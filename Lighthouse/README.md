# Lighthouse 1.1.1

> **Beta, for testing.** This mod is on the `beta` branch so others can try it before it goes to `main`.
> Bugs and remarks: Axeblade (axeblade346 on the Sklotopolis forums) or an issue on this repository.

Client mod for Wurm Unlimited: a lit streetlamp named **Lighthouse** becomes a lighthouse with a turning light.

![Four lighthouses with 3 to 8 beams, seen from far away at night](screenshots/far-away.png)

1. Place a streetlamp (lamp, hanging lamp, torch lamp or imperial street lamp, in any metal and colour) and light it.
2. Right-click it, choose **Lighthouse...**, pick a name, the number of beams and pulse, and press **Rename**. Only the
   lamp's last owner or a GM can do this. Renaming the lamp yourself works as well.
3. The beams turn in the air and flash when they pass you, with a soft glow round the lamp. The light takes the colour of
   the lamp, so dyed lamps work.

| Name | What you get |
|---|---|
| `Lighthouse` | 1 beam |
| `Lighthouse 2` | 2 beams, opposite each other |
| `Lighthouse 8` | 8 beams, evenly spaced (8 is the most) |
| `Lighthouse 8 Pulse` | the same, and the light slowly dims to off and comes back |
| `Lighthouse North 2` | a name of your own in between works too (20 letters at most in all) |

Only players who have this mod see the turning light. The beams show until the lamps are out of local range. The mod also
remembers lighthouses you have passed, and is meant to keep showing them from farther away, for steering at sea.

## FPS cost

Measured in game on SkloGraphics Ultra, with 4 lighthouses lit:

| Where | Lighthouses off | Lighthouses on |
|---|---|---|
| Near the lamps | 30 FPS | 26-27 FPS |
| About 150 to 320 m away | 30 FPS | 28 FPS |

With [SkloGraphics](https://gitlab.com/Dominikk/SkloGraphics) 1.1 or newer (by Dominikk) a spotlight for each beam also sweeps over the ground
and walls, up to 12 in all; the other lighthouses get a softer moving light. SkloGraphics is not needed and not included, and none of its code is used here; without it all of them get
the softer light.

Console (F1): `lighthouse` shows what is on and the street lamps near you; `lighthouse on|off`, `lighthouse forget`,
`lighthouse reload`, and `lighthouse <setting> <value>` changes a setting and saves it, for example `lighthouse turnSeconds 20`.

Full description: [Lighthouse-README.txt](Lighthouse-README.txt). Settings: [mods/lighthouse.properties](mods/lighthouse.properties).

**Download (beta):** [Lighthouse-1.1.1-beta.zip](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/Lighthouse-1.1.1/Lighthouse-1.1.1-beta.zip). Copy the zip's `mods` folder into `WurmLauncher` (game closed).
Needs [Ago's client mod loader](https://github.com/ago1024/WurmClientModLauncher).

**Licence:** [MIT](../LICENSE). Use the code in your own mods; just credit all the makers and note that their code is under the MIT licence.
