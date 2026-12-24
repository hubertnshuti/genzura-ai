"""Write the files the Android app needs: model, website endings, official and popular websites.
Usage: python training/export_assets.py <data folder> <model .npz> <allowed false-alarm rate>"""
import json, struct, sys, zipfile
from pathlib import Path
import numpy as np, pandas as pd
from sklearn.feature_extraction.text import HashingVectorizer
from sklearn.linear_model import LogisticRegression
from build_data import ICANN, PRIVATE, registered, tranco, allbad, clean
RAW, FPR = Path(sys.argv[1]), float(sys.argv[3]); ROOT = Path(__file__).resolve().parents[1]
A = ROOT / "app/app/src/main/assets"; T = ROOT / "app/app/src/test/resources"
m = np.load(sys.argv[2]); w, bias = m["w"], float(m["b"]); hi = int(Path(sys.argv[2]).stem.split("_")[2])
scale = float(np.abs(w).max() / 127); q = np.round(w / scale).astype(np.int8)
hv = HashingVectorizer(analyzer="char", ngram_range=(2, hi), n_features=len(w), alternate_sign=False, binary=True, norm="l2", lowercase=False)
score = lambda H: hv.transform("^" + h + "$" for h in H) @ (q.astype(float) * scale) + bias
d = pd.read_csv(RAW / "v2.csv.gz", keep_default_na=False); va = d[d.split == "valid"]; s = score(va.host)
a = float(LogisticRegression().fit(s.reshape(-1, 1), va.label).coef_[0][0])
cut = float(np.quantile(s[va.label.values == 0], 1 - FPR)); b = float(np.log(.6 / .4) - a * cut)
A.mkdir(parents=True, exist_ok=True)
(A / "name_model.bin").write_bytes(struct.pack("<iiiffff", 0x325A4E47, len(w), hi, scale, bias, a, b) + q.tobytes())
(A / "suffixes.txt").write_text("\n".join(sorted(ICANN)) + "\n#private\n" + "\n".join(sorted(PRIVATE)), encoding="utf-8", newline="\n")
off = pd.read_csv(ROOT / "data/rwanda/official_sites.csv")
(A / "official.tsv").write_text("\n".join(f"{h}\t{n}" for h, n in zip(off.host, off.name)), encoding="utf-8", newline="\n")
badgroups = {registered(h) for h in allbad if registered(h) == h}
known = [h for i, h in enumerate(tranco[:10000]) if clean(h) == h and registered(h) == h and registered(h, ICANN) == h and (i < 1000 or h not in badgroups)]
(A / "known.txt").write_text("\n".join(known), encoding="utf-8", newline="\n")
te = d[d.split == "test"]; pd.DataFrame({"host": te.host, "label": te.label, "source": te.source}).to_csv(RAW / "test.tsv", sep="\t", index=False)
v = te.sample(200, random_state=1); (T / "model_vectors.tsv").write_text("\n".join(f"{h}\t{x:.9f}" for h, x in zip(v.host, score(v.host))), encoding="utf-8", newline="\n")
print("known", len(known), "official", len(off), "a", a, "b", b, "cut", cut, "model bytes", len(w))
