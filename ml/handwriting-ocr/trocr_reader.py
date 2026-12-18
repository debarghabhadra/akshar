"""Microsoft TrOCR small handwritten (ONNX export by Xenova), English only, for comparison in
bench.py. Greedy decoding without the key/value cache (slow but simple).

usage: TrocrReader(DIR).read(grey_word_image) -> text
"""
import json, os
import numpy as np
import cv2
import onnxruntime as ort


class TrocrReader:
    def __init__(self, d, quantized=True):
        q = "_quantized" if quantized else ""
        self.enc = ort.InferenceSession(os.path.join(d, "onnx", f"encoder_model{q}.onnx"), providers=["CPUExecutionProvider"])
        self.dec = ort.InferenceSession(os.path.join(d, "onnx", f"decoder_model_merged{q}.onnx"), providers=["CPUExecutionProvider"])
        tj = json.load(open(os.path.join(d, "tokenizer.json"), encoding="utf-8"))
        v = tj["model"]["vocab"]  # SentencePiece unigram: [[piece, score], ...]
        self.vocab = {i: p[0] for i, p in enumerate(v)} if isinstance(v, list) else {i: p for p, i in v.items()}
        self.special = {t["id"] for t in tj.get("added_tokens", []) if t.get("special")}
        cfg = json.load(open(os.path.join(d, "config.json")))
        g = json.load(open(os.path.join(d, "generation_config.json")))
        self.start = g.get("decoder_start_token_id", cfg.get("decoder_start_token_id", 2))
        self.eos = g.get("eos_token_id", 2)
        self.dec_inputs = {i.name: i for i in self.dec.get_inputs()}

    def read(self, grey, max_len=24):
        im = cv2.cvtColor(cv2.resize(grey, (384, 384)), cv2.COLOR_GRAY2RGB).astype(np.float32) / 255.0
        x = ((im - 0.5) / 0.5).transpose(2, 0, 1)[None]
        hid = self.enc.run(None, {self.enc.get_inputs()[0].name: x})[0]
        ids = [self.start]
        for _ in range(max_len):
            feed = {"input_ids": np.array([ids], np.int64), "encoder_hidden_states": hid}
            for n, i in self.dec_inputs.items():
                if n.startswith("past_key_values"):
                    shape = [1 if isinstance(s, str) and "batch" in s else (0 if isinstance(s, str) else s) for s in i.shape]
                    feed[n] = np.zeros(shape, np.float32)
                elif n == "use_cache_branch":
                    feed[n] = np.array([False])
            logits = self.dec.run(None, feed)[0]
            nxt = int(logits[0, -1].argmax())
            if nxt == self.eos:
                break
            ids.append(nxt)
        text = "".join(self.vocab.get(i, "") for i in ids[1:] if i not in self.special)
        return text.replace("\u2581", " ").strip()
