"""Train and evaluate the Genzura v2 website-name model.
Usage: python training/train_v2.py <data folder> [hash bits] [longest n-gram]"""
import sys, time
from pathlib import Path
import numpy as np, pandas as pd
from sklearn.feature_extraction.text import HashingVectorizer
from sklearn.linear_model import SGDClassifier
from sklearn.metrics import roc_auc_score
RAW = Path(sys.argv[1]); BITS = int(sys.argv[2]) if len(sys.argv) > 2 else 18; HI = int(sys.argv[3]) if len(sys.argv) > 3 else 5
d = pd.read_csv(RAW / "v2.csv.gz", keep_default_na=False)
hv = HashingVectorizer(analyzer="char", ngram_range=(2, HI), n_features=2**BITS, alternate_sign=False, binary=True, norm="l2", lowercase=False, dtype=np.float32)
vec = lambda h: hv.transform("^" + x + "$" for x in h)
t = time.time(); tr = d[d.split == "train"].sample(frac=1, random_state=42); X = vec(tr.host); print("vectorised", X.shape, X.nnz, round(time.time() - t), flush=True)
y = tr.label.values; w = np.where(tr.source == "rwanda", 10.0, 1.0)
va = d[d.split == "valid"]; Xv = vec(va.host); best = None
for a in (1e-6, 2e-7):
    t = time.time(); m = SGDClassifier(loss="log_loss", alpha=a, max_iter=8, tol=None, random_state=42, average=True).fit(X, y, sample_weight=w)
    auc = roc_auc_score(va.label, m.decision_function(Xv)); print("alpha", a, "valid AUC %.4f" % auc, round(time.time() - t), "s", flush=True)
    if best is None or auc > best[0]: best = (auc, a, m)
m = best[2]; neg = np.sort(m.decision_function(Xv)[va.label.values == 0])
te = d[d.split == "test"].copy(); te["s"] = m.decision_function(vec(te.host)); print("test AUC %.4f" % roc_auc_score(te.label, te.s))
for fpr in (.05, .03, .02, .01):
    c = neg[int(len(neg) * (1 - fpr))]; p = te.s >= c; tp = (p & (te.label == 1)).sum()
    print("valid FPR %.2f cut %.3f -> test recall %.3f fpr %.3f precision %.3f" % (fpr, c, tp / (te.label == 1).sum(), p[te.label == 0].mean(), tp / p.sum()), te[te.label == 0].assign(p=p).groupby("source").p.mean().round(3).to_dict())
np.savez(RAW / f"m_{BITS}_{HI}.npz", w=m.coef_[0], b=m.intercept_[0])
