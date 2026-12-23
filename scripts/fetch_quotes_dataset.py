#!/usr/bin/env python3
"""
Downloads motivational and inspirational quotes from public internet datasets
and packages exactly 100,000 unique quotes into compressed asset shards
(app/src/main/assets/quotes/chunk_00.tsv.gz .. chunk_99.tsv.gz) plus metadata.json.
"""

import csv
import gzip
import json
import os
import re
import sys
import urllib.request
from datetime import datetime, timezone

TARGET_COUNT = 100_000
SHARD_COUNT = 100
QUOTES_PER_SHARD = TARGET_COUNT // SHARD_COUNT
MAX_QUOTE_LEN = 140
MIN_QUOTE_LEN = 18

MOTIVATIONAL_KEYWORDS = {
    "inspirational", "motivational", "motivation", "success", "wisdom",
    "life", "happiness", "hope", "courage", "dreams", "positive",
    "growth", "perseverance", "education", "learning", "strength",
    "determination", "leadership", "mindfulness", "gratitude", "purpose",
    "ambition", "confidence", "discipline", "optimism", "future",
    "change", "work", "kindness", "peace", "truth", "knowledge",
    "creativity", "faith", "passion", "focus", "believe", "achieve",
}

SOURCES = [
    ("asuender/motivational-quotes", "https://huggingface.co/datasets/asuender/motivational-quotes/resolve/main/quotes.jsonl"),
    ("jstet/quotes-500k", "https://huggingface.co/datasets/jstet/quotes-500k/resolve/main/quotes.csv"),
]

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
PROJECT_ROOT = os.path.dirname(SCRIPT_DIR)
ASSETS_DIR = os.path.join(PROJECT_ROOT, "app", "src", "main", "assets", "quotes")
CACHE_DIR = "/tmp/expense_ledger_quotes_cache"

WHITESPACE_RE = re.compile(r"\s+")


def clean_text(text: str) -> str:
    if not text:
        return ""
    text = text.replace("\t", " ").replace("\r", " ").replace("\n", " ")
    text = WHITESPACE_RE.sub(" ", text).strip()
    text = text.strip('"“”\' ')
    return text


def clean_author(author: str) -> str:
    author = clean_text(author)
    if not author:
        return "Unknown"
    # Trim trailing book title after comma if very long
    if "," in author and len(author) > 28:
        author = author.split(",", 1)[0].strip()
    if len(author) > 36:
        author = author[:36].strip()
    return author or "Unknown"


def is_ascii_readable(s: str) -> bool:
    if not s:
        return False
    ascii_chars = sum(1 for c in s if ord(c) < 128)
    return (ascii_chars / len(s)) >= 0.92


def download_file(url: str, dest: str) -> None:
    if os.path.exists(dest) and os.path.getsize(dest) > 0:
        print(f"Using cached {dest}")
        return
    os.makedirs(os.path.dirname(dest), exist_ok=True)
    print(f"Downloading {url} ...")
    req = urllib.request.Request(url, headers={"User-Agent": "ExpenseLedger-DatasetBuilder/1.0"})
    with urllib.request.urlopen(req, timeout=120) as resp, open(dest, "wb") as out:
        while True:
            chunk = resp.read(1024 * 256)
            if not chunk:
                break
            out.write(chunk)
    print(f"Downloaded {os.path.getsize(dest) / (1024*1024):.1f} MB -> {dest}")


def main() -> None:
    os.makedirs(CACHE_DIR, exist_ok=True)
    os.makedirs(ASSETS_DIR, exist_ok=True)

    seen = set()
    priority_quotes = []   # Strongly motivational / inspirational quotes
    secondary_quotes = []  # General clean short quotes to reach 100,000

    # 1. Dedicated motivational quotes dataset
    jsonl_path = os.path.join(CACHE_DIR, "motivational_quotes.jsonl")
    download_file(SOURCES[0][1], jsonl_path)
    with open(jsonl_path, "r", encoding="utf-8", errors="ignore") as f:
        for line in f:
            line = line.strip()
            if not line:
                continue
            try:
                obj = json.loads(line)
            except json.JSONDecodeError:
                continue
            q = clean_text(obj.get("quote", ""))
            a = clean_author(obj.get("author", ""))
            if MIN_QUOTE_LEN <= len(q) <= MAX_QUOTE_LEN and is_ascii_readable(q):
                key = q.lower()
                if key not in seen:
                    seen.add(key)
                    priority_quotes.append((q, a))

    print(f"Loaded {len(priority_quotes)} dedicated motivational quotes.")

    # 2. Large 500k public quotes dataset
    csv_path = os.path.join(CACHE_DIR, "quotes_500k.csv")
    download_file(SOURCES[1][1], csv_path)
    csv.field_size_limit(min(sys.maxsize, 10_000_000))

    with open(csv_path, "r", encoding="utf-8", errors="ignore") as f:
        reader = csv.DictReader(f)
        for row in reader:
            q = clean_text(row.get("quote", ""))
            if not (MIN_QUOTE_LEN <= len(q) <= MAX_QUOTE_LEN):
                continue
            if not is_ascii_readable(q):
                continue
            key = q.lower()
            if key in seen:
                continue

            a = clean_author(row.get("author", ""))
            cats = (row.get("category") or "").lower()
            is_motivational = any(kw in cats for kw in MOTIVATIONAL_KEYWORDS)

            seen.add(key)
            if is_motivational:
                priority_quotes.append((q, a))
            elif len(priority_quotes) + len(secondary_quotes) < TARGET_COUNT + 20_000:
                secondary_quotes.append((q, a))

            if len(priority_quotes) >= TARGET_COUNT:
                break

    print(f"Priority motivational quotes: {len(priority_quotes)}, secondary clean quotes: {len(secondary_quotes)}")

    combined = priority_quotes[:TARGET_COUNT]
    if len(combined) < TARGET_COUNT:
        needed = TARGET_COUNT - len(combined)
        combined.extend(secondary_quotes[:needed])

    if len(combined) < TARGET_COUNT:
        raise RuntimeError(f"Only collected {len(combined)} quotes; expected {TARGET_COUNT}.")

    # Clean old shard files
    for fname in os.listdir(ASSETS_DIR):
        if fname.endswith(".tsv.gz") or fname == "metadata.json":
            os.remove(os.path.join(ASSETS_DIR, fname))

    total_compressed_bytes = 0
    for shard_idx in range(SHARD_COUNT):
        start = shard_idx * QUOTES_PER_SHARD
        end = start + QUOTES_PER_SHARD
        shard_path = os.path.join(ASSETS_DIR, f"chunk_{shard_idx:02d}.tsv.gz")
        with gzip.open(shard_path, "wt", encoding="utf-8", compresslevel=9) as gz:
            for q, a in combined[start:end]:
                gz.write(f"{q}\t{a}\n")
        total_compressed_bytes += os.path.getsize(shard_path)

    metadata = {
        "version": 1,
        "totalQuotes": len(combined),
        "shardCount": SHARD_COUNT,
        "quotesPerShard": QUOTES_PER_SHARD,
        "format": "tsv.gz",
        "compressedBytes": total_compressed_bytes,
        "sources": [src[0] for src in SOURCES],
        "generatedAtUtc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
    }
    meta_path = os.path.join(ASSETS_DIR, "metadata.json")
    with open(meta_path, "w", encoding="utf-8") as mf:
        json.dump(metadata, mf, indent=2)

    print(
        f"Packaged {len(combined)} quotes into {SHARD_COUNT} shards "
        f"({total_compressed_bytes / (1024*1024):.2f} MB total) -> {ASSETS_DIR}"
    )


if __name__ == "__main__":
    main()
