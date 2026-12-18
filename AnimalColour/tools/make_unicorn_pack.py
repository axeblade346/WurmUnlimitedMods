"""Makes mods/animalcolour/unicorn-barding.jar for Animal Colour.

The unicorn model (Unicorn.wom) gets the horse's barding parts (Cloth_barding, Leather_barding, Chain_barding,
with their LODs) from Horse_main.wom - both models use the same skeleton - plus copies of the unicorn body named
BodyBarded01/02/03, which the game shows instead of the plain body while barding is worn.
The pack also holds what the game looks for next to the model (properties.xml, the animations and textures it
uses), all copied unchanged from the game's own graphics.jar.

Run:  python -I tools/make_unicorn_pack.py   (from the AnimalColour folder)
Needs womlib.py from the WOM converter (path below) and the game's graphics.jar.
"""
import copy
import os
import re
import sys
import zipfile

WOMLIB = r"D:/WORKSPACE/Wom to OBJ PYTHON/WOM-Converter"
GRAPHICS = r"I:/SteamLibrary/steamapps/common/Wurm Unlimited/WurmLauncher/packs/graphics.jar"
if not os.path.isfile(GRAPHICS):
    GRAPHICS = r"D:/WORKSPACE/WurmJars/graphics.jar"
HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(HERE, "mods", "animalcolour", "unicorn-barding.jar")

sys.path.insert(0, WOMLIB)
import womlib  # noqa: E402

FOLDER = "creatures/horse/"
ANIMS = ["Horse_Idle", "Horse_Idle1", "Horse_Idle2", "Horse_Idle3", "Horse_Walk", "Horse_Gallop", "Horse_Kick",
         "Horse_Wounded", "Horse_Die"]
TEXTURES = ["Unicorn.dds", "u_cm.dds", "shoe.png", "saddle1.dds", "bridle.dds", "saddlebag.dds", "sack512.dds",
            "cloth_barding_512.dds", "leather_barding_512.dds", "chain_barding_512.dds"]


def main():
    g = zipfile.ZipFile(GRAPHICS)
    uni = womlib.read_wom(g.read(FOLDER + "Unicorn.wom"))
    horse = womlib.read_wom(g.read(FOLDER + "Horse_main.wom"))
    if [j["name"] for j in horse["joints"]] != [j["name"] for j in uni["joints"]][:len(horse["joints"])]:
        raise SystemExit("the unicorn and horse skeletons differ; not safe to merge")

    meshes = list(uni["meshes"])
    added = []
    # the plain unicorn body again, under the names the game shows while barding is worn
    for m in uni["meshes"]:
        if m["name"].startswith("bodyMesh"):
            for n in ("01", "02", "03"):
                c = copy.deepcopy(m)
                c["name"] = "BodyBarded" + n + m["name"][len("bodyMesh"):]
                meshes.append(c)
                added.append(c["name"])
    # the barding itself, from the horse
    for m in horse["meshes"]:
        if "_barding" in m["name"]:
            meshes.append(copy.deepcopy(m))
            added.append(m["name"])
    model = {"meshes": meshes, "joints": uni["joints"]}
    wom = womlib.write_wom(model)
    womlib.read_wom(wom)  # reads back

    props = g.read(FOLDER + "properties.xml").decode("utf-8", "replace")
    sec = re.search(r"<Unicorn\.wom>.*?</Unicorn\.wom>", props, re.S)
    if not sec:
        raise SystemExit("no Unicorn.wom section in properties.xml")
    props_out = "<properties>\n\t\t" + sec.group(0) + "\n</properties>\n"

    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    tmp = OUT + ".part"
    with zipfile.ZipFile(tmp, "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr("mappings.txt",
                   "# Animal Colour: the unicorn model with barding parts (only shows barding when the unicorn wears it)\n"
                   "model.creature.quadraped.unicorn = " + FOLDER + "Unicorn.wom\n")
        z.writestr(FOLDER + "Unicorn.wom", wom)
        z.writestr(FOLDER + "properties.xml", props_out)
        for a in ANIMS:
            z.writestr(FOLDER + "anim/" + a + ".wom", g.read(FOLDER + "anim/" + a + ".wom"))
        for t in TEXTURES:
            z.writestr(FOLDER + t, g.read(FOLDER + t))
    os.replace(tmp, OUT)
    print("made", OUT, os.path.getsize(OUT), "bytes; added meshes:", ", ".join(added))


if __name__ == "__main__":
    main()
