#!/usr/bin/env python3
"""Rebuild the Spanish word list from the pinned FrequencyWords source."""

import argparse
import hashlib
from pathlib import Path
import re
import unicodedata

EXPECTED = "dcff3ad4316192f4dc4ff7d26e637c6ff314ef1ca0f3f720c5649018a71056c0"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path, help="Pinned es_50k.txt from FrequencyWords")
    args = parser.parse_args()
    data = args.source.read_bytes()
    if hashlib.sha256(data).hexdigest() != EXPECTED:
        raise ValueError("Unexpected source revision")
    words = {}
    for line in data.decode("utf-8-sig").splitlines():
        fields = line.split()
        if len(fields) != 2:
            continue
        word = unicodedata.normalize("NFC", fields[0].lower())
        count = fields[1]
        if re.fullmatch("[a-záéíóúüñ]+", word) and len(word) <= 30 and count.isdigit() and int(count) > 0:
            words[word] = max(words.get(word, 0), int(count))
    output = Path(__file__).resolve().parents[1] / "app/src/main/assets/words_es.txt"
    output.write_bytes("".join(f"{word} {count}\n" for word, count in sorted(words.items())).encode("utf-8"))
    print(f"Bundled {len(words)} Spanish words.")


if __name__ == "__main__":
    main()
