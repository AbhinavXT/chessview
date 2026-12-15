"""Build the bundled puzzle subset from the Lichess puzzle database (CC0, https://database.lichess.org/#puzzles).

Usage (run by hand, rarely; output is committed):
  curl -sL https://database.lichess.org/lichess_db_puzzle.csv.zst | zstd -dc | python3 -I tools/lichess_subset.py > app/src/main/assets/lichess_puzzles.csv

Reads the decompressed dump on stdin, writes the subset to stdout, a summary to stderr.
Deterministic: stable hash order, no randomness. Output: "#lichess-puzzles <dump date> <count>", then
"id,fen,moves,rating,themes" and the rows sorted by (rating, id). Set --date to the dump's "last updated" date.
Filter: RatingDeviation<=90, Popularity>=80, NbPlays>=500, rating 400-3000. Stratified into 26 rating buckets
with an equal cap (spare supply is redistributed), then every trainable theme is topped up to 300 rows.
"""
import argparse, csv, hashlib, io, sys

META = {"oneMove", "short", "long", "veryLong", "opening", "middlegame", "endgame",
        "master", "masterVsMaster", "superGM", "advantage", "crushing", "equality"}
BUCKETS, TOPUP = 26, 300
COLS = ["PuzzleId", "FEN", "Moves", "Rating", "RatingDeviation", "Popularity", "NbPlays", "Themes"]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--count", type=int, default=50000)
    ap.add_argument("--date", default="2026-12-02")
    a = ap.parse_args()
    rd = csv.reader(io.TextIOWrapper(sys.stdin.buffer, encoding='utf-8', newline=''))
    head = next(rd)
    try:
        ix = [head.index(c) for c in COLS]
    except ValueError as e:
        sys.exit(f"missing column: {e}")
    rows = []  # (hash, id, fen, moves, rating, themes)
    for r in rd:
        i, fen, mv, rt, dev, pop, plays, th = (r[k] for k in ix)
        rt = int(rt)
        if int(dev) <= 90 and int(pop) >= 80 and int(plays) >= 500 and 400 <= rt <= 3000:
            rows.append((hashlib.sha1(i.encode()).hexdigest(), i, fen, mv, rt, th))
    rows.sort()
    bucket = lambda row: min((row[4] - 400) // 100, BUCKETS - 1)
    pool = {}
    for row in rows:
        pool.setdefault(bucket(row), []).append(row)

    by_theme = {}
    for row in rows:
        for t in row[5].split():
            if t not in META:
                by_theme.setdefault(t, []).append(row)

    def fill(forced):
        # equal cap per bucket, spare supply of small buckets flows to larger ones
        chosen = {r[1]: r for r in forced}
        need = a.count - len(chosen)
        avail = {b: [r for r in v if r[1] not in chosen] for b, v in pool.items()}
        order = sorted(avail, key=lambda b: len(avail[b]))
        for n, b in enumerate(order):
            k = min(len(avail[b]), need // (len(order) - n))
            need -= k
            for row in avail[b][:k]:
                chosen[row[1]] = row
        return chosen

    chosen = fill([])
    forced = []
    for t, lst in sorted(by_theme.items()):
        if sum(1 for r in lst if r[1] in chosen) < min(TOPUP, len(lst)):
            forced += lst[:TOPUP]
    chosen = fill(forced)
    out = sorted(chosen.values(), key=lambda r: (r[4], r[1]))
    assert len(out) == a.count, f"only {len(out)} rows available"
    cnt = {}
    for row in out:
        for t in row[5].split():
            if t not in META:
                cnt[t] = cnt.get(t, 0) + 1
    for t, lst in by_theme.items():
        assert cnt.get(t, 0) >= min(TOPUP, len(lst)), f"theme {t} short"
    sys.stdout.write(f"#lichess-puzzles {a.date} {len(out)}\n")
    w = csv.writer(sys.stdout, lineterminator="\n")
    w.writerow(["id", "fen", "moves", "rating", "themes"])
    for row in out:
        w.writerow([row[1], row[2], row[3], row[4], row[5]])
    bc = {}
    for row in out:
        bc[bucket(row)] = bc.get(bucket(row), 0) + 1
    for b in range(BUCKETS):
        print(f"bucket {400 + 100 * b}: {bc.get(b, 0)} of {len(pool.get(b, []))}", file=sys.stderr)
    for t in sorted(cnt):
        print(f"theme {t}: {cnt[t]} of {len(by_theme[t])}", file=sys.stderr)


main()
