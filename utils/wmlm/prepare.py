"""Acquire pinned, digest-verified model artifacts and build an offline context index."""

import collections
import gzip
import hashlib
import struct
import urllib.request
from pathlib import Path

BASE = Path(__file__).resolve().parent
OUTPUT = BASE.parents[1] / "app/src/main/assets/offline"
DATA = "https://raw.githubusercontent.com/wasi-master/wmkeyboard-data/801f31a4e314999b586ca6f5162396f65de17bc0/data/bn/"
DIGESTS = {
    "bn_rom_context.wmlm": "2a43d0dcfb739546ad37ebdb9d0dfccf1684aabc8530122fd95dc42ed1e7b6f1",
    "bn_rom_bigrams.txt.gz": "7a3888ec1a007d98eb8c2bd157d7852708bd0425c570549f01ae861e6c6950b2",
    "bn_rom_trigrams.txt.gz": "55ffc38b9aefec4cdd0603919c4da7a16c77d3b2a583ac927e09201bf19122c8",
}


def artifact(name):
    cached = (OUTPUT if name.endswith(".wmlm") else BASE / ".engine") / name
    if cached.exists() and hashlib.sha256(cached.read_bytes()).hexdigest() == DIGESTS[name]:
        return cached
    with urllib.request.urlopen(DATA + name, timeout=60) as response:
        data = response.read()
    if hashlib.sha256(data).hexdigest() != DIGESTS[name]:
        raise ValueError(f"Unexpected file digest for {name}")
    cached.write_bytes(data)
    return cached


def main():
    OUTPUT.mkdir(parents=True, exist_ok=True)
    (BASE / ".engine").mkdir(exist_ok=True)
    artifact("bn_rom_context.wmlm")
    rows = collections.defaultdict(collections.Counter)
    for name in ("bn_rom_bigrams.txt.gz", "bn_rom_trigrams.txt.gz"):
        with gzip.open(artifact(name), "rb") as source:
            for line in source:
                *history, word, count = line.lower().split()
                if all(token.isalpha() for token in history + [word]):
                    rows[b" ".join(history)][word] += int(count)
    payload = bytearray(struct.pack(">4sI", b"SBN1", len(rows)))
    for key, counts in sorted(rows.items()):
        best = counts.most_common(8)
        payload.extend(struct.pack(">B", len(key)) + key)
        payload.extend(struct.pack(">IB", sum(counts.values()), len(best)))
        for word, count in best:
            payload.extend(struct.pack(">B", len(word)) + word + struct.pack(">h", count))
    (OUTPUT / "bn_rom.sfngrams").write_bytes(payload)
    print(f"{len(rows)} contexts, {len(payload)} bytes")


if __name__ == "__main__":
    main()
