"""Second stage: gradient boosting on the letter score plus shape features. Also scores the v1 model on the same test."""
import sys, time, math
from pathlib import Path
import numpy as np, pandas as pd, joblib
from sklearn.ensemble import HistGradientBoostingClassifier
from sklearn.feature_extraction.text import HashingVectorizer
from sklearn.linear_model import SGDClassifier
from sklearn.metrics import roc_auc_score
from build_data import ICANN, BOTH, suffix_len
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "model")); from features import extract_features
RAW = Path(sys.argv[1]); BITS = int(sys.argv[2]); HI = int(sys.argv[3])
d = pd.read_csv(RAW / "v2.csv.gz", keep_default_na=False).sample(frac=1, random_state=42).reset_index(drop=True)
t0 = time.time(); lap = lambda s: print(s, round(time.time() - t0), "s", flush=True)
V1 = np.array([extract_features(h) for h in d.host], dtype=np.float32)
def shape(h):
    p = h.split("."); n = suffix_len(p, ICANN); m = suffix_len(p, BOTH); name = p[-(n + 1)] if len(p) > n else p[0]; sub = ".".join(p[:-(n + 1)])
    v = sum(c in "aeiou" for c in name); return [len(p) - n - 1, m > n, len(name), len(sub), name.count("-"), sum(c.isdigit() for c in name), v / len(name), len(set(name)) / len(name), sum(c.isdigit() for c in sub), n]
S = np.hstack([V1, np.array([shape(h) for h in d.host], dtype=np.float32)]); lap("features")
hv = HashingVectorizer(analyzer="char", ngram_range=(2, HI), n_features=2**BITS, alternate_sign=False, binary=True, norm="l2", lowercase=False, dtype=np.float32)
X = hv.transform("^" + h + "$" for h in d.host); lap("letters")
y = d.label.values; tr = np.where(d.split == "train")[0]; va = (d.split == "valid").values; te = (d.split == "test").values
w = np.where(d.source == "rwanda", 10.0, 1.0); mk = lambda: SGDClassifier(loss="log_loss", alpha=1e-6, max_iter=8, tol=None, random_state=42, average=True)
z = np.zeros(len(d)); fold = pd.util.hash_array(d.group.values.astype(object)) % 3
for k in range(3):
    a, b = tr[fold[tr] != k], tr[fold[tr] == k]; z[b] = mk().fit(X[a], y[a], sample_weight=w[a]).decision_function(X[b])
full = mk().fit(X[tr], y[tr], sample_weight=w[tr]); z[va | te] = full.decision_function(X[va | te]); lap("letter model")
Z = np.column_stack([z, S]).astype(np.float32)
gb = HistGradientBoostingClassifier(max_iter=300, learning_rate=.08, max_leaf_nodes=48, min_samples_leaf=60, random_state=42, early_stopping=False).fit(Z[tr], y[tr], sample_weight=w[tr]); lap("trees")
v1 = joblib.load(Path(__file__).resolve().parents[1] / "model/genzura_model.joblib").predict_proba(V1)[:, 1]
def show(n, s):
    neg = np.sort(s[va & (y == 0)]); print(n, "test AUC %.4f" % roc_auc_score(y[te], s[te]))
    for f in (.05, .03, .02, .01):
        c = neg[int(len(neg) * (1 - f))]; p = s >= c; src = d.source.values
        print("   FPR %.2f recall %.3f fpr %.3f" % (f, p[te & (y == 1)].mean(), p[te & (y == 0)].mean()), {q: round(p[te & (y == 0) & (src == q)].mean(), 3) for q in ("phiusiil", "rwanda", "tranco", "umbrella")})
p = v1 >= .35; print("V1 as shipped: recall %.3f fpr %.3f" % (p[te & (y == 1)].mean(), p[te & (y == 0)].mean()), {q: round(p[te & (y == 0) & (d.source == q)].mean(), 3) for q in ("phiusiil", "rwanda", "tranco", "umbrella")})
show("V1", v1); show("letters", z); show("stack", gb.predict_proba(Z)[:, 1])
joblib.dump({"w": full.coef_[0].astype(np.float32), "b": full.intercept_[0], "hi": HI, "gb": gb}, RAW / f"stack_{BITS}_{HI}.joblib")
