#!/usr/bin/env bash
set -euo pipefail

if [ "$#" -lt 2 ]; then
    echo "用法: $0 <archive.jsonl> <expected_sha256>" >&2
    exit 1
fi

ARCHIVE_FILE="$1"
EXPECTED_SHA="$2"

if [ ! -f "$ARCHIVE_FILE" ]; then
    echo "归档文件不存在: $ARCHIVE_FILE" >&2
    exit 1
fi

ACTUAL_SHA="$(sha256sum "$ARCHIVE_FILE" | awk '{print $1}')"
if [ "$ACTUAL_SHA" != "$EXPECTED_SHA" ]; then
    echo "归档文件校验和不匹配: expected=$EXPECTED_SHA actual=$ACTUAL_SHA" >&2
    exit 1
fi

python3 - "$ARCHIVE_FILE" <<'PY'
import hashlib
import json
import sys

path = sys.argv[1]
rows = 0
expected_prev = None
last_hash = "0" * 64
header_prev = None
header_root = None

with open(path, encoding="utf-8") as stream:
    for line in stream:
        if not line.strip():
            continue
        item = json.loads(line)
        if item.get("type") == "PROOF_HEADER":
            header_prev = item["prevHashOfFirst"]
            header_root = item["rootHashOfLast"]
            continue
        if item.get("type") != "ROW":
            continue
        prev = item["prev_hash"]
        canonical = item["canonicalJson"]
        actual = hashlib.sha256(canonical.encode("utf-8") + prev.encode("ascii")).hexdigest()
        if actual != item["rowHash"]:
            raise SystemExit(f"行哈希不一致 chainSeq={item['chainSeq']} expected={actual} actual={item['rowHash']}")
        if expected_prev is not None and prev != expected_prev:
            raise SystemExit(f"链断裂 chainSeq={item['chainSeq']} expectedPrev={expected_prev} actualPrev={prev}")
        if expected_prev is None and header_prev is not None and prev != header_prev:
            raise SystemExit(f"首行 prevHash 与 PROOF_HEADER 不一致 chainSeq={item['chainSeq']}")
        expected_prev = actual
        last_hash = actual
        rows += 1

if rows == 0:
    raise SystemExit("归档文件无 ROW 记录")
if header_root is not None and last_hash != header_root:
    raise SystemExit(f"末行 rowHash 与 PROOF_HEADER 根不一致 expected={header_root} actual={last_hash}")
print(f"归档恢复演练校验通过：rows={rows} rootHash={last_hash}")
PY
