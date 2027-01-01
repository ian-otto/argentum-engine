# BASELINE-v1: full-game throughput of the distributed workload

A fixed set of real games for comparing the speed of two engine builds **on the same host**. It plays
complete `live` vs `live` games through match-series [feed mode](match-series.md#feed-mode), the path the
distributed worker runs, with full logs and the full card registry.

It measures the legacy wall-clock-limited mode. Fixed-effort replay (REPLAY-v1) is a different workload;
don't compare numbers between the two.

```bash
scripts/baseline-v1 --out "$PWD/build/baseline/run1" --threads 5 --sets body,tail
```

Each run needs a new `--out` directory. The results are in its `summary.json`, one entry per set and repeat.

## Workload

The fixtures are in `ai/src/test/resources/arena/baseline-v1/`. `manifest.json` pins their SHA-256, and the
script refuses to run if a file differs.

| Set | Games | What it is |
|---|---|---|
| `warmup` | 5 | Played first and never counted |
| `body` | 25 | Random sample of games that took up to 300 s on the worker they came from |
| `tail` | 10 | Random sample of games that took longer than 300 s there |

All games use agent `live` in both seats, a 50-turn cap and a 900 s time limit.

**Where they come from.** One contribution worker's first 1,874 distinct games of an evolution run on
2026-12-31, at engine `8b512933e0`. Deck lists, seat order, seeds and card order are the ones the worker was
sent, so a replay starts as the same game. Games were drawn with a fixed random seed, each candidate deck at
most once per set and each opponent at most twice. Candidate decks (`candN`) are evolved 60-card-plus lists;
`refN` are the opponents they were tested against.

**Report `body` and `tail` separately.** On that worker, games over 300 s were 3.5% of games but 45% of
game-thread time. An average over the two sets is not an average over the real workload.

## Metrics

- **`completedPerHour`** (primary): completed games per hour with every game slot busy, which is
  `threads × 3600 × completed ÷ total game time`. A closed set ends with idle slots that a fed worker doesn't
  have, so the plain wall-clock rate is reported separately as `completedPerHourWall`.
- **`cpuSec`**: CPU used by the whole engine JVM during the set, including GC and JIT threads.
- Attempted, completed, timed-out, otherwise incomplete and failed games are counted separately. Only
  completed games count towards the rate; the time of all of them does.
- `startupAndWarmupSec` covers Gradle, JVM start, registry loading and the warm-up games. It is not part of
  any rate.

## Reading a comparison

- Games are **not repeatable** in this mode. A decision stops at a wall-clock limit, so a faster or idler
  machine searches further and can choose a different move. Two runs of the same build start identically and
  then drift apart, which changes game length. Repeat runs and compare totals, not single games.
- For the same reason a faster engine gains less here than its speedup: where a decision hits its limit, it
  searches more instead of finishing sooner.
- Run the two builds side by side or alternating, with the same threads, heap and JVM flags, and say what
  else the host was doing.
