"""Voegt per molen het rijksmonumentnummer toe ("rm": "26483") aan ios/Molenwind/Resources/molens.json.

Bron: research/rce_molens.geojson (RCE-molendataset), koppeling op Ten Bruggencate-nummer (TBGCNUMMER = id).
De app linkt de foto-credit daarmee naar monumentenregister.cultureelerfgoed.nl/monumenten/<rm>.
Gebruik (vanuit de repo-root): python3 research/rce_monument_koppelen.py
"""
import json

MOLENS = "ios/Molenwind/Resources/molens.json"
RCE = "research/rce_molens.geojson"

rm = {}
for f in json.load(open(RCE, encoding="utf-8"))["features"]:
    p = f["properties"]
    if p.get("TBGCNUMMER") and (p.get("RMONNUMMER") or "").strip().isdigit():
        rm[p["TBGCNUMMER"]] = p["RMONNUMMER"].strip()

molens = json.load(open(MOLENS, encoding="utf-8"))
for m in molens:
    m.pop("rm", None)
    if m["id"] in rm:
        m["rm"] = rm[m["id"]]
print(f'{sum("rm" in m for m in molens)} van {len(molens)} molens hebben een rijksmonumentnummer')
json.dump(molens, open(MOLENS, "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))
