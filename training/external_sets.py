"""Test sets from sources that were not used for training. Owners (registered names) seen in training are removed."""
import json, random, re, sys
from pathlib import Path
import pandas as pd
from build_data import clean, registered, RAW, tranco
d = pd.read_csv(RAW / "v2.csv.gz", keep_default_na=False); seen = set(d.group[d.split != "test"]); random.seed(7)
out = RAW / "sets"; out.mkdir(exist_ok=True); top = set(tranco[:200000])
def save(name, hosts, label):
    rows = sorted({h for h in map(clean, hosts) if h and registered(h) not in seen}); rows = rows if len(rows) < 20000 else random.sample(rows, 20000)
    pd.DataFrame({"host": rows, "label": label, "source": name}).to_csv(out / f"{name}.tsv", sep="\t", index=False); print(name, len(rows))
save("openphish_today", open(RAW / "openphish.txt"), 1)
save("destroylist", [h for h in json.load(open(RAW / "pdest.json")) if registered(h) not in top], 1)
(RAW / "test.tsv").replace(out / "heldout.tsv")
