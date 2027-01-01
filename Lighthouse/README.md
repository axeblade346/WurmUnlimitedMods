# Lighthouse 1.2.1

> **Beta, for testing.** This mod is on the `beta` branch so others can try it before it goes to `main`.
> Bugs and remarks: Axeblade (axeblade346 on the Sklotopolis forums) or an issue on this repository.

Client mod for Wurm Unlimited: a lit streetlamp named **Lighthouse** becomes a lighthouse with a turning light.

![Four lighthouses with 3 to 8 beams, seen from above at night](screenshots/night-from-above.jpg)

![A red lighthouse up close at night, lighting up the ground](screenshots/close-up.jpg)

![Lighthouse beams behind a guard tower, seen from the road by day](screenshots/from-the-road-by-day.jpg)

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

Only players who have this mod see the turning light.

## Remembered lighthouses

Be close to a lighthouse once, lit or not, and the mod remembers it. From then on you see its beams from much farther away,
up to 4 km, so you can steer by them at sea. Lighthouses in caves are not remembered.

Type `lighthouse` in the console (F1) for a list of the ones near you and the remembered ones, nearest first, with their
position, how far away they are and a link to the web map:

```
Lighthouse : on, 0 near you, 2 remembered on this server, 2 shown now, spotlight : on
  Lighthouse North 2 : X 1000, Y 500, Z 120, 480 metres away, remembered, 2 beams
  Lighthouse 8 Pulse : X 1100, Y 520, Z about 80, 890 metres away, remembered, 8 beams and pulse
```

"Z about" becomes exact once you have been near the lamp for a moment. Under each lighthouse there is also a map link, if the
server sends one. Sklotopolis does; type `/gps` once if the links are missing.

## Settings window

Every setting is in one window: main menu > **Mod settings** > **Lighthouse**, or type `lighthouse gui` in the console (F1).
A change works at once and is saved. The few settings that wait for the next login say so when you hover their name. **Undo**
brings back what you had when you opened the window, **Defaults** the mod's own settings.

## FPS cost

Measured in game on SkloGraphics Ultra, with 4 lighthouses lit:

| Where | Lighthouses off | Lighthouses on |
|---|---|---|
| Near the lamps | 30 FPS | 26-27 FPS |
| About 150 to 320 m away | 30 FPS | 28 FPS |

With [SkloGraphics](https://gitlab.com/Dominikk/SkloGraphics) 1.1 or newer (by Dominikk) a spotlight for each beam also sweeps over the ground
and walls, up to 12 in all; the other lighthouses get a softer moving light. SkloGraphics is not needed and not included, and none of its code is used here; without it all of them get
the softer light.

Console (F1): `lighthouse` shows what is on and the list above; `lighthouse on|off`, `lighthouse forget`,
`lighthouse reload`, and `lighthouse <setting> <value>` changes a setting and saves it, for example `lighthouse turnSeconds 20`.

Full description: [Lighthouse-README.txt](Lighthouse-README.txt). Settings: [mods/lighthouse.properties](mods/lighthouse.properties).

**Download (beta):** [Lighthouse-1.2.1-beta.zip](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/Lighthouse-1.2.1/Lighthouse-1.2.1-beta.zip). Copy the zip's `mods` folder into `WurmLauncher` (game closed).
Needs [Ago's client mod loader](https://github.com/ago1024/WurmClientModLauncher).

**Licence:** [MIT](../LICENSE). Use the code in your own mods; just credit all the makers and note that their code is under the MIT licence.
