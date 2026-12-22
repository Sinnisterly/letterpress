#!/usr/bin/env python3
"""Rebuild the supplemental English typing assets from the pinned SymSpell data."""

import argparse
from collections import defaultdict
import hashlib
from pathlib import Path
import re

SOURCE_HASHES = {
    "frequency_dictionary_en_82_765.txt": "c604e1121e398ae7c7fbf777f11e0a0f2fa66eda932cb9fba1321466cf3acd7b",
    "frequency_bigramdictionary_en_243_342.txt": "fd892a160184101dd7ae807ac5a302d01fcea1c47304181a8ed7ed9c94545bcd",
}
CHAT_WORDS = (
    "emoji emojis wifi bluetooth smartphone smartphones touchscreen texted texting texter dm dms "
    "lol lmao rofl idk tbh brb btw irl imo imho asap fyi afaik rn ngl omw omg ttyl thx pls plz yep "
    "nope yup gonna wanna gotta kinda sorta lemme gimme yall reddit youtube discord github android "
    "samsung pixel app apps livestream livestreaming screenshot screenshots livestreamer podcast podcasts "
    "meme memes hashtag hashtags username usernames login logins logout selfie selfies emojiing photobomb "
    "wifi hotspot touchscreen autofill autocomplete autocorrect swipe swiping"
)
CHAT_PHRASES = (
    "good morning|good night|good evening|thank you|thanks for|see you|how are|are you|i am|i want|"
    "i went|i have|i can|i will|i think|i need|want to|went to|going to|to go|to be|too much|too many|"
    "nice to|talk to|let me|let us|on my|just a|can you|could you|will you|we can|we are|you are|"
    "you can|that is|in mourning|have a|happy birthday|good luck|at home|at work|this is|it is|"
    "love you|miss you|be right|right back"
)


def valid_word(word):
    return len(word) <= 30 and re.fullmatch("[a-z]+(?:'[a-z]+)*", word) is not None


def source_lines(root, name):
    data = (root / name).read_bytes()
    if hashlib.sha256(data).hexdigest() != SOURCE_HASHES[name]:
        raise ValueError(f"Unexpected source revision: {name}")
    return data.decode("utf-8-sig").splitlines()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path, help="Folder containing both pinned SymSpell frequency files")
    args = parser.parse_args()
    assets = Path(__file__).resolve().parents[1] / "app/src/main/assets"

    original = {word: int(count) for word, count in
                (line.split() for line in (assets / "words_en.txt").read_text(encoding="utf-8").splitlines())}
    extra = {}
    for line in source_lines(args.source, "frequency_dictionary_en_82_765.txt"):
        fields = line.split()
        if len(fields) != 2:
            continue
        word, count = fields
        if valid_word(word) and word not in original and count.isdigit() and int(count) > 0:
            extra[word] = max(extra.get(word, 0), int(count))
    for word in CHAT_WORDS.split():
        if word not in original:
            extra.setdefault(word, 250000)

    words = {**extra, **original}
    pairs = defaultdict(dict)
    for line in source_lines(args.source, "frequency_bigramdictionary_en_243_342.txt"):
        fields = line.split()
        if len(fields) != 3:
            continue
        first, second, count = fields
        if (first in words and second in words and count.isdigit() and int(count) > 0
                and valid_word(first) and valid_word(second)):
            pairs[first][second] = int(count)

    curated = defaultdict(set)
    for phrase in CHAT_PHRASES.split("|"):
        first, second = phrase.split()
        if first in words and second in words:
            curated[first].add(second)
    selected = {}
    for first, followers in pairs.items():
        if words[first] < 100000:
            continue
        ranked = dict(sorted(followers.items(), key=lambda pair: (-pair[1], pair[0]))[:12])
        for second in curated[first]:
            ranked.setdefault(second, followers.get(second, max(100000, max(followers.values()) // 20)))
        for second, count in ranked.items():
            selected[first, second] = count
    for first, followers in curated.items():
        for second in followers:
            selected.setdefault((first, second), 100000)

    (assets / "words_en_extra.txt").write_bytes(
        "".join(f"{word} {count}\n" for word, count in sorted(extra.items())).encode("utf-8"))
    (assets / "bigrams_en.txt").write_bytes(
        "".join(f"{first} {second} {count}\n" for (first, second), count in sorted(selected.items())).encode("utf-8"))
    print(f"Retained {len(original)} original words; added {len(extra)} words and {len(selected)} pairs.")


if __name__ == "__main__":
    main()
