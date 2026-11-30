"""Check identity of executable code, assets and language fallbacks in the distribution."""
from pathlib import Path
from zipfile import ZipFile
import json

root = Path("build/editions")
packs = sorted(root.glob("kill-effect-*.jar"))
assert len(packs) == 2, packs
shared = None
for jar in packs:
    code = jar.stem.rsplit("-", 1)[-1]
    locale = {"en": "en_us", "ru": "ru_ru"}[code]
    path = "assets/killeffect/lang/"
    expected = json.loads(Path("src/main/resources", path, locale+".json").read_text())
    with ZipFile(jar) as z:
        assert z.testzip() is None and len(z.namelist()) == len(set(z.namelist()))
        for key in ("en_us","ru_ru"):
            assert json.loads(z.read(path+key+".json")) == expected
        meta = json.loads(z.read("fabric.mod.json"))
        assert meta["id"]=="killeffect" and meta["environment"]=="client"
        assert meta["version"] in jar.name and meta["icon"] in z.namelist()
        bits = {p: z.read(p) for p in z.namelist() if not p.startswith(path) and p!="fabric.mod.json"}
        assert any(p.endswith("Marionette.class") for p in bits)
        if shared is not None:
            assert bits == shared
        shared = bits
    print(jar.name, len(expected), "translation keys verified")
