"""HTR-ConvText (DAIR-Group, Apache 2.0) line reader, for comparison only (not for the phone:
66M parameters, PyTorch). The checkpoint is loaded with torch's weights-only unpickler, so no code
from the file runs. The alphabet is IAM's 79 characters in sorted order (80 outputs with blank),
which matches the checkpoint's head.
usage: HtrConvReader(DIR) where DIR holds iam.pth and code/ (the repo's model/ folder).
"""
import os, sys
import numpy as np
import cv2

ALPHABET = " !\"#&'()*+,-./0123456789:;?ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz"
H, W = 64, 512


class HtrConvReader:
    def __init__(self, d, pad="right"):
        import torch
        import numpy.dtypes as D
        from numpy._core.multiarray import _reconstruct
        sys.path.insert(0, os.path.join(d, "code"))
        from model import htr_convtext
        self.torch = torch
        G = [_reconstruct, np.ndarray, np.dtype] + [getattr(D, n) for n in dir(D) if n.endswith("DType")]
        with torch.serialization.safe_globals(G):
            ck = torch.load(os.path.join(d, "iam.pth"), map_location="cpu", weights_only=True)
        sd = {k.replace("module.", ""): v for k, v in ck["state_dict_ema"].items()}
        self.m = htr_convtext.create_model(nb_cls=80, img_size=[H, W])
        self.m.load_state_dict(sd, strict=True)
        self.m.eval()
        self.pad = pad
        torch.set_num_threads(4)

    def prep(self, img):
        h, w = img.shape
        nw = max(8, min(W, int(round(w * H / h))))
        g = cv2.resize(img, (nw, H), interpolation=cv2.INTER_AREA).astype(np.float32) / 255.0
        out = np.ones((H, W), np.float32)
        x0 = 0 if self.pad == "right" else (W - nw) // 2
        out[:, x0:x0 + nw] = g
        return out

    def read(self, img):
        x = self.torch.from_numpy(self.prep(img))[None, None]
        with self.torch.no_grad():
            lg = self.m(x)[0].numpy()
        idx = lg.argmax(-1)
        out, prev = [], 0
        for i in idx:
            if i != prev and i != 0:
                out.append(ALPHABET[i - 1])
            prev = i
        return "".join(out)
