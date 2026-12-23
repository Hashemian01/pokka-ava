#!/usr/bin/env python3
"""
Strip unused Mimi voice-cloning encoder tensors from the official
pokka-mini-q8/model.safetensors while keeping every flow_lm and vocos
tensor byte-for-byte identical (reduces model size by ~18.6 MB).

Usage:
    python3 scripts/strip_mimi.py app/src/main/assets/pokka-mini-q8/model.safetensors
"""

import hashlib
import json
import os
import struct
import sys


def strip_mimi(src_path: str) -> None:
    dst_path = src_path + ".nomimi"
    orig_size = os.path.getsize(src_path)

    with open(src_path, "rb") as f:
        header_len = struct.unpack("<Q", f.read(8))[0]
        header = json.loads(f.read(header_len).decode("utf-8"))
        payload_offset = 8 + header_len

        keep = []
        removed_count = 0
        removed_bytes = 0
        for key, meta in header.items():
            if key == "__metadata__":
                continue
            start, end = meta["data_offsets"]
            if key.startswith("mimi."):
                removed_count += 1
                removed_bytes += end - start
            else:
                keep.append((start, end, key, meta))
        keep.sort(key=lambda item: item[0])

        new_header = {}
        if "__metadata__" in header:
            new_header["__metadata__"] = header["__metadata__"]

        cursor = 0
        for start, end, key, meta in keep:
            length = end - start
            new_header[key] = {
                "dtype": meta["dtype"],
                "shape": meta["shape"],
                "data_offsets": [cursor, cursor + length],
            }
            cursor += length

        header_raw = json.dumps(new_header, separators=(",", ":")).encode("utf-8")
        pad = (8 - ((8 + len(header_raw)) % 8)) % 8
        header_raw += b" " * pad

        hashes = {}
        with open(dst_path, "wb") as out:
            out.write(struct.pack("<Q", len(header_raw)))
            out.write(header_raw)
            for start, end, key, _ in keep:
                f.seek(payload_offset + start)
                data = f.read(end - start)
                if len(data) != end - start:
                    raise RuntimeError(f"Short read for tensor {key}")
                hashes[key] = hashlib.sha256(data).hexdigest()
                out.write(data)

    # Verify every remaining tensor matches byte-for-byte
    with open(dst_path, "rb") as f:
        hlen2 = struct.unpack("<Q", f.read(8))[0]
        hdr2 = json.loads(f.read(hlen2).decode("utf-8"))
        base2 = 8 + hlen2
        if base2 % 8 != 0:
            raise RuntimeError("Output header is not 8-byte aligned")
        if any(k.startswith("mimi.") for k in hdr2):
            raise RuntimeError("Unexpected mimi tensor in output")
        if len(hdr2) - (1 if "__metadata__" in hdr2 else 0) != len(hashes):
            raise RuntimeError("Tensor count mismatch")
        for key, expected_hash in hashes.items():
            s, e = hdr2[key]["data_offsets"]
            f.seek(base2 + s)
            if hashlib.sha256(f.read(e - s)).hexdigest() != expected_hash:
                raise RuntimeError(f"SHA-256 mismatch for tensor {key}")

    new_size = os.path.getsize(dst_path)
    os.replace(dst_path, src_path)
    print(f"Stripped {removed_count} mimi tensors ({removed_bytes / 1024 / 1024:.2f} MB)")
    print(f"Verified {len(hashes)} remaining tensors byte-for-byte identical")
    print(f"Size: {orig_size} -> {new_size} bytes ({new_size / 1024 / 1024:.2f} MB)")


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit(f"Usage: {sys.argv[0]} <path/to/model.safetensors>")
    strip_mimi(sys.argv[1])
