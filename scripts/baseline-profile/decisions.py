#!/usr/bin/env python3
"""Summarise a decision-probe file: decisions.py <csv> [last N games = a separate set]

Columns: kind, ms, hit a time limit, tier (0 TRIVIAL .. 3 CRITICAL, -1 none), permanents, turn, thread,
playout searches, searches that left an option without a playout, options, options without a playout,
longest playout ms, longest stretch between clock checks ms, ms in playouts.
"""
import sys

LIMIT = {2: 2000, 3: 5000}
rows = []
for line in open(sys.argv[1]):
    p = line.strip().split(",")
    if len(p) == 14:
        rows.append((float(p[1]), p[2] == "true", int(p[3]), int(p[5]), p[6], *map(int, p[7:])))

# A game starts where a thread's turn number drops. Games already running on each thread come first.
starts, last = [], {}
for i, r in enumerate(rows):
    if r[4] in last and r[3] < last[r[4]] - 1:
        starts.append(i)
    last[r[4]] = r[3]
split = starts[-int(sys.argv[2])] if len(sys.argv) > 2 else len(rows)

for name, part in (("first", rows[:split]), ("last", rows[split:])):
    if not part:
        continue
    total = sum(r[0] for r in part)
    share = lambda ms: f"{100 * ms / total:.1f}% of time"
    searched = [r for r in part if r[5]]
    lone = [r for r in searched if r[5] == 1 and r[7] == 1]
    skipped = [r for r in searched if r[6]]
    print(f"{name}: {len(part)} decisions, {total / 1000:.0f} s, {len(searched)} with playouts")
    print("  hit a limit:", sum(r[1] for r in part), share(sum(r[0] for r in part if r[1])))
    print("  past the nominal limit:", share(sum(max(0, r[0] - LIMIT.get(r[2], 1e12)) for r in part)))
    print("  only one option:", len(lone), share(sum(r[11] for r in lone)))
    print("  some option without a playout:", len(skipped), f"({sum(r[8] for r in skipped)} of {sum(r[7] for r in skipped)} options)")
    print("  longest decision, playout, stretch between clock checks (ms):",
          *(max(r[k] for r in part) for k in (0, 9, 10)))
