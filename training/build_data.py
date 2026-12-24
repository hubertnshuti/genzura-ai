"""Build the Genzura v2 dataset: one row per host, with label, source, group and split.

Usage: python training/build_data.py <folder with downloaded lists>
Every host of one registered domain goes to the same split, so test websites are really new.
"""
import csv, ipaddress, json, random, re, sys, zipfile
from collections import Counter
from pathlib import Path
import numpy as np, pandas as pd

RAW = Path(sys.argv[1]); ROOT = Path(__file__).resolve().parents[1]
random.seed(42)
HOST = re.compile(r"^(?=.{4,120}$)([a-z0-9_]([a-z0-9_-]{0,61}[a-z0-9_])?\.)+[a-z][a-z0-9-]{1,30}$")

def load_psl(path):
    icann, private, cur = set(), set(), None
    for line in open(path, encoding="utf-8"):
        s = line.strip()
        if "BEGIN ICANN" in s: cur = icann
        elif "BEGIN PRIVATE" in s: cur = private
        elif s and not s.startswith("//"): cur.add(s.encode("idna").decode() if not s.isascii() and "*" not in s and "!" not in s else s)
    return icann, private
ICANN, PRIVATE = load_psl(RAW / "psl.dat"); BOTH = ICANN | PRIVATE

def suffix_len(parts, rules):
    best = 1
    for i in range(len(parts)):
        n = len(parts) - i; name = ".".join(parts[i:])
        if "!" + name in rules: return n - 1
        if name in rules or (i + 1 < len(parts) and "*." + ".".join(parts[i + 1:]) in rules): best = max(best, n)
    return best
def registered(host, rules=BOTH):
    p = host.split("."); return ".".join(p[-(suffix_len(p, rules) + 1):])
def clean(h):
    h = h.strip().lower().rstrip("."); h = re.sub(r"^https?://", "", h); h = re.split(r"[/?#:]", h)[0]
    h = h[4:] if h.startswith("www.") else h
    return h if HOST.match(h) else None

def ranked(name): return [l.split(",")[1] for l in zipfile.ZipFile(RAW / name).read("top-1m.csv").decode().split("\n") if "," in l]
tranco = [h.strip() for h in ranked("tranco.zip")]; umbrella = [h.strip() for h in ranked("umbrella.zip")]
top = set(tranco[:200000])

phi = pd.read_csv(ROOT / "data/genzura_features.csv.gz", usecols=["host", "label"], keep_default_na=False)
rows = {}                                                   # host -> (label, source)
bad = [(h, "phishing_database") for h in open(RAW / "pd_active.txt", encoding="utf-8")] + [(h, "phiusiil") for h in phi.host[phi.label == 1]]
random.shuffle(bad); per = Counter(); allbad = set()
for h, s in bad:
    h = clean(h)
    if not h: continue
    allbad.add(h); g = registered(h, ICANN)
    if registered(h) in top or h in top: continue           # hacked or shared genuine sites: the name is not the clue
    if h in rows or per[g] >= 40: continue                  # no single service may dominate
    per[g] += 1; rows[h] = (1, s)
good = []
for name in ("rw_crawl.txt", "rw_hosts.txt"):
    if (RAW / name).exists(): good += [(h, "rwanda") for h in open(RAW / name)]
good += [(h, "rwanda") for h in tranco if h.endswith(".rw")] + [(h, "phiusiil") for h in phi.host[phi.label == 0]]
good += [(h, "tranco") for h in tranco[:100000] + random.sample(tranco[100000:], 150000)]
noise = re.compile(r"\d{3,}|[0-9a-f]{12,}|--|akamai|cloudfront|googlevideo|fbcdn|windows\.net|amazonaws|nflx|\.arpa|\.local|\.lan$|_")
good += [(h, "umbrella") for h in umbrella if h.count(".") >= 2 and not noise.search(h)]
per = Counter()
for h, s in good:
    h = clean(h)
    if not h or h in rows or h in allbad: continue
    g = registered(h, ICANN)
    if s == "umbrella" and per[g] >= 4: continue
    per[g] += 1; rows[h] = (0, s)
pos = [h for h in rows if rows[h][0]]; neg = [h for h in rows if not rows[h][0]]
d = pd.DataFrame([(h, *rows[h]) for h in rows], columns=["host", "label", "source"])
d["group"] = d.host.map(registered)
g = sorted(set(d.group)); random.shuffle(g)
cut = {x: ("test" if i < .15 * len(g) else "valid" if i < .25 * len(g) else "train") for i, x in enumerate(g)}
d["split"] = d.group.map(cut)
if __name__ == "__main__":
  out = RAW / "v2.csv.gz"; d.to_csv(out, index=False, compression="gzip")
  print(d.groupby(["label", "source", "split"]).size().unstack().fillna(0).astype(int)); print(len(d))
