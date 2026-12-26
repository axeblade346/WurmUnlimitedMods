# Lighthouse 1.0.2

> **Beta, for testing.** This mod is on the `beta` branch so others can try it before it goes to `main`.
> Bugs and remarks: Axeblade (axeblade346 on the Sklotopolis forums) or an issue on this repository.

Client mod for Wurm Unlimited: a lit streetlamp named **Lighthouse** becomes a lighthouse with a turning light.

1. Place a streetlamp (lamp, hanging lamp, torch lamp or imperial street lamp, in any metal and colour) and light it.
2. Rename it to `Lighthouse`. `Lighthouse North` or `lighthouse 2` works as well.
3. A beam turns in the air and flashes when it passes you, with a soft glow round the lamp. The light takes the colour of
   the lamp, so dyed lamps work.

Only players who have this mod see the turning light. Lighthouses you have passed are remembered and still shown from
farther away, so you can steer by them at sea.

With [SkloGraphics](https://gitlab.com/Dominikk/SkloGraphics) 1.1 or newer (by Dominikk) a spotlight also sweeps over the ground
and walls. SkloGraphics is not needed and not included, and none of its code is used here; without it the soft glow is larger
instead.

Console (F1): `lighthouse` shows what is on and the street lamps near you; `lighthouse on|off`, `lighthouse forget`,
`lighthouse reload`, and `lighthouse <setting> <value>` changes a setting and saves it, for example `lighthouse turnSeconds 20`.

Full description: [Lighthouse-README.txt](Lighthouse-README.txt). Settings: [mods/lighthouse.properties](mods/lighthouse.properties).

**Download (beta):** [Lighthouse-1.0.2-beta.zip](https://github.com/axeblade346/WurmUnlimitedMods/releases/download/Lighthouse-1.0.2/Lighthouse-1.0.2-beta.zip). Copy the zip's `mods` folder into `WurmLauncher` (game closed).
Needs [Ago's client mod loader](https://github.com/ago1024/WurmClientModLauncher).

**Licence:** [MIT](../LICENSE). Use the code in your own mods; just credit all the makers and note that their code is under the MIT licence.
