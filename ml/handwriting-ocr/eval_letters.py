"""Letter-level scores for the letter model on handwriting it never saw in training.
usage: python eval_letters.py MODEL letters.npz [OUT.json]"""
import json, sys
import numpy as np
from hwocr_common import CLASSES, EN_IDX, HI_IDX, VOWELS, NO_MIRROR, emnist_holdout_mask
from hwocr import LetterModel

model = LetterModel(sys.argv[1]); d = np.load(sys.argv[2])
hold = emnist_holdout_mask(d["emnist_train_y"])
sets = {
    "English letters (EMNIST, unseen writers a-s + held-out t-z)": (np.concatenate([d["emnist_test_X"], d["emnist_train_X"][hold]]), np.concatenate([d["emnist_test_y"], d["emnist_train_y"][hold]]), EN_IDX),
    "Hindi consonants (DHCD test)": (d["dhcd_test_X"], d["dhcd_test_y"], HI_IDX),
    "Hindi vowels (synthetic test)": None,
}
vow = np.isin(d["synth_test_y"], [CLASSES.index("hi:" + v) for v in VOWELS])
sets["Hindi vowels (synthetic test)"] = (d["synth_test_X"][vow], d["synth_test_y"][vow], HI_IDX)
res = {}
for name, (X, y, allowed) in sets.items():
    cp, fp = model.predict(X)
    m = np.zeros(cp.shape[1], bool); m[allowed] = True
    pred = np.where(m, cp, 0).argmax(1)
    acc = float(np.mean(pred == y))
    # written backwards: mirror each mirrorable letter and ask the form head
    mir = np.array([CLASSES[v] not in NO_MIRROR for v in y])
    _, fpm = model.predict(X[mir][:, :, ::-1])
    rev_recall = float(np.mean(fpm.argmax(1) == 1))
    false_rev = float(np.mean(fp[mir].argmax(1) == 1))
    res[name] = {"n": int(len(y)), "letter_accuracy": round(acc, 4), "backwards_found": round(rev_recall, 4), "backwards_false_alarm": round(false_rev, 4)}
    if "English" in name:
        for a, b in (("b", "d"), ("p", "q")):
            ia, ib = CLASSES.index("en:" + a), CLASSES.index("en:" + b)
            sel = y == ia
            res[name][f"{a}_read_as_{b}"] = round(float(np.mean(pred[sel] == ib)), 4)
print(json.dumps(res, indent=1, ensure_ascii=False))
if len(sys.argv) > 3:
    json.dump(res, open(sys.argv[3], "w"), ensure_ascii=False, indent=1)
