"""Reproducible behavioral simulator and benchmark. No personal data."""

import json
from pathlib import Path

import numpy as np
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import (
    accuracy_score,
    average_precision_score,
    confusion_matrix,
    f1_score,
    precision_score,
    recall_score,
    roc_auc_score,
)
from sklearn.preprocessing import StandardScaler

ROOT = Path(__file__).resolve().parents[1]
SEED = 42


def features(w):
    a, b, c, d, e = w
    return [
        sum(w),
        e,
        d + e - a - b,
        sum(x > 0 for x in w),
        max(w),
        sum(abs(w[i] - w[i - 1]) for i in range(1, 5)),
    ]


def dataset():
    # Users differ in preferred pace and persistence. Sessions may stop early.
    rng = np.random.default_rng(SEED)
    rows = []
    for uid in range(500):
        pace = rng.lognormal(0, 0.24)
        persistence = rng.uniform(0.69, 0.95)
        for _ in range(4):
            counts = []
            state = int(rng.choice(3, p=[0.28, 0.47, 0.25]))
            for t in range(36):
                if t >= 5 and rng.random() < [0.15, 0.04, 0.012][state]:
                    break
                if rng.random() > persistence:
                    state = int(rng.choice(3, p=[0.3, 0.43, 0.27]))
                counts.append(
                    int(min(10, rng.poisson([0.43, 1.65, 4.1][state] * pace)))
                )
            for end in range(5, len(counts) + 1, 3):
                w = counts[end - 5 : end]
                future = counts[end : end + 3]
                y = int(len(future) == 3 and min(future) > 0 and sum(future) >= 8)
                rows.append((uid, features(w), y, int(dense(w))))
    return [np.asarray(x) for x in zip(*rows)]


def dense(w):
    return sum(w[-3:]) >= 8 and min(w[-3:]) > 0


def metrics(y, pred):
    return dict(
        accuracy=accuracy_score(y, pred),
        precision=precision_score(y, pred, zero_division=0),
        recall=recall_score(y, pred),
        f1=f1_score(y, pred),
        matrix=confusion_matrix(y, pred).tolist(),
    )


def main():
    users, x, y, rule = dataset()
    tr = users < 350
    va = (users >= 350) & (users < 425)
    te = users >= 425
    scaler = StandardScaler().fit(x[tr])
    model = LogisticRegression(random_state=SEED, max_iter=1000).fit(
        scaler.transform(x[tr]), y[tr]
    )
    scores = model.predict_proba(scaler.transform(x))[:, 1]
    cuts = np.arange(20, 81) / 100
    cutoff = float(max(cuts, key=lambda t: f1_score(y[va], scores[va] >= t)))
    weights = model.coef_[0] / scaler.scale_
    bias = float(model.intercept_[0] - weights @ scaler.mean_)
    assert np.allclose(scores, 1 / (1 + np.exp(-(x @ weights + bias))))
    export = dict(weights=weights.tolist(), bias=bias, threshold=cutoff)
    examples = [
        [0] * 5,
        [1, 1, 2, 1, 2],
        [1, 2, 3, 4, 5],
        [6, 4, 5, 4, 3],
        [2, 4, 0, 0, 0],
    ]
    report = dict(
        data="synthetic",
        seed=SEED,
        users=500,
        sessions=2000,
        windows=[int(t.sum()) for t in (tr, va, te)],
        test_positives=int(y[te].sum()),
        threshold=cutoff,
        roc_auc=roc_auc_score(y[te], scores[te]),
        average_precision=average_precision_score(y[te], scores[te]),
        logistic=metrics(y[te], scores[te] >= cutoff),
        rule=metrics(y[te], rule[te]),
        checks=[
            dict(
                bins=w,
                score=float(model.predict_proba(scaler.transform([features(w)]))[0, 1]),
            )
            for w in examples
        ],
    )
    (ROOT / "shared/model.json").write_text(json.dumps(export, indent=2) + "\n")
    (ROOT / "ml/results.json").write_text(json.dumps(report, indent=2) + "\n")
    print(json.dumps(report, indent=2))


if __name__ == "__main__":
    main()
