"""Build the optional Edge TPU English context projection from the bundled SFLM.

Run from the project root with NumPy and SciPy. No user data is read.
"""
from pathlib import Path
import struct

import numpy as np
from scipy.sparse import csr_matrix, vstack

WIDTH = 256
OUTPUTS = 32768
PAIRS = 8192


def build():
    data = Path("app/src/main/assets/lm/en_context.sflm").read_bytes()
    magic, version, count, _, scale, length = struct.unpack_from(">4sIIfII", data)
    assert magic == b"SFLM" and version == 1 and count >= OUTPUTS
    words = data[24:24 + length].split(b"\n")
    offset = 24 + length + (count + 1) * 4

    def read(dtype, n=1):
        nonlocal offset
        values = np.frombuffer(data, dtype, n, offset)
        offset += values.nbytes
        return values

    def rows(n):
        starts = read(">i4", n + 1)
        size = int(read(">i4")[0])
        columns = read(">u2", size)
        # Temper high counts so related but less common continuations contribute.
        scores = 10 ** (-0.6 * read("u1", size).astype(np.float32) / scale)
        return csr_matrix((scores, columns, starts), shape=(n, count + 1))

    ids = np.argsort(read("u1", count + 1)[1:], kind="stable")[:OUTPUTS] + 1
    bigrams = rows(count + 1)[ids][:, ids]
    keys = read(">u4", int(read(">i4")[0]))
    triples = rows(len(keys))[:, ids]
    index = np.zeros(count + 1, dtype=np.int32) - 1
    index[ids] = np.arange(OUTPUTS)
    first, last = index[keys >> 16], index[keys & 65535]
    valid = np.flatnonzero((first >= 0) & (last >= 0))
    chosen = valid[np.argsort(-np.diff(triples.indptr)[valid], kind="stable")[:PAIRS]]
    assert len(chosen) == PAIRS
    pairs = np.column_stack((first[chosen], last[chosen]))
    matrix = vstack((bigrams, triples[chosen] + 0.25 * bigrams[last[chosen]]), format="csr")
    norms = np.sqrt(matrix.multiply(matrix).sum(axis=1).A1)
    matrix = matrix.multiply(1 / np.maximum(norms[:, None], 1e-6)).tocsr()

    # Randomized subspace iteration learns a shared basis for both context lengths.
    rng = np.random.default_rng(42)
    basis = rng.standard_normal((OUTPUTS, WIDTH), dtype=np.float32)
    for _ in range(3):
        basis = np.linalg.qr(matrix.T @ (matrix @ basis), mode="reduced")[0]
    # Rotate both sides together to distribute large components before quantizing.
    basis = basis @ np.linalg.qr(rng.standard_normal((WIDTH, WIDTH), dtype=np.float32))[0]
    features = matrix @ basis

    def quantize(x):
        return np.clip(np.rint(x * 512) + 128, 0, 255).astype("u1").tobytes()

    path = Path("app/src/release/assets/offline/context.sftpu")
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("wb") as out:
        out.write(b"SFT1")
        for i in ids:
            word = words[i - 1]
            out.write(struct.pack(">B", len(word)) + word)
        out.write(pairs.astype(">u2").tobytes())
        out.write(quantize(features))
        out.write(quantize(basis))
    print(path, path.stat().st_size)


if __name__ == "__main__":
    build()
