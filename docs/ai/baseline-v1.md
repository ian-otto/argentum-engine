# BASELINE-v1: full-game throughput of the distributed workload

A fixed set of real games for comparing the speed of two engine builds **on the same host**. It plays
complete `live` vs `live` games through match-series [feed mode](match-series.md#feed-mode), the path the
distributed worker runs, with full logs and the full card registry.

It measures the legacy wall-clock-limited mode. Fixed-effort replay (REPLAY-v1) is a different workload;
don't compare numbers between the two.

```bash
scripts/baseline-v1 --out "$PWD/build/baseline/run1" --threads 5 --sets body,body,tail
```

Each run needs a new `--out` directory. The results are in its `summary.json`, one entry per set played.

Every run first plays the warm-up games and then the whole `body` set once without counting it (`"counted": false`
in the summary). The JIT needs that long: with 5 games at a time, the first pass over `body` took about 35% longer
than the second one in the same JVM. A distributed worker's JVM runs for hours, so only warm numbers describe it.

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

**Report `body` and `tail` separately.** Over one full 7-hour engine run on that worker (8,116 attempts), those
over 300 s were 3.4% of attempts but 29% of game-thread time. An average over the two sets is not an average
over the real workload: to estimate the effect on a worker, weight the change in time by about 70% for `body`
and 30% for `tail`.

## Metrics

- **`completedPerHour`** (primary): completed games per hour with every game slot busy, which is
  `threads × 3600 × completed ÷ total game time`. A closed set ends with idle slots that a fed worker doesn't
  have, so the plain wall-clock rate is reported separately as `completedPerHourWall`.
- **`cpuSec`**: CPU used by the whole engine JVM during the set, including GC and JIT threads.
- Attempted, completed, timed-out, otherwise incomplete and failed games are counted separately. Only
  completed games count towards the rate; the time of all of them does.
- `startupAndWarmupGamesSec` covers Gradle, JVM start, registry loading and the warm-up games. It is not part
  of any rate.

## Reading a comparison

- Games are **not guaranteed to repeat** in this mode. A decision stops at a wall-clock limit, so a faster or
  idler machine can search further and choose a different move. Most `body` games do repeat exactly, because few
  of their decisions reach a limit; `tail` games often don't, and then their length changes. Compare
  `actionStreamHash` (the last field of each row in `engine/finished.jsonl`) to see which games stayed the same.
- For the same reason a faster engine can gain less here than its speedup: where a decision hits its limit, it
  searches more instead of finishing sooner.
- Run the two builds side by side or alternating, with the same threads, heap and JVM flags, and say what
  else the host was doing.
