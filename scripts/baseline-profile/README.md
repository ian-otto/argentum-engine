# Profiling BASELINE-v1

Tools behind the CPU and allocation reports for [BASELINE-v1](../../docs/ai/baseline-v1.md). Percentages from
these runs are not games/hour: recording costs about 6%.

**CPU, allocation, GC and locks.** Record with JFR, then sum the stacks for the part of the run you want. The
times are UTC; leave out the uncounted first pass.

```bash
scripts/baseline-v1 --out "$PWD/build/baseline/prof" --threads 5 --sets body,tail \
  --jvm-args="-XX:StartFlightRecording=filename=$PWD/build/prof.jfr,settings=profile,maxsize=1500m"
java -Xmx20g scripts/baseline-profile/JfrStacks.java build/prof.jfr build/prof \
  body=2027-01-01T03:57:00Z/2027-01-01T04:03:00Z
scripts/baseline-profile/stacks.py build/prof/cpu.tsv body 20     # or alloc.tsv
cat build/prof/sum.txt                                            # GC, locks, file writes
```

**AI decisions.** `decision-probe.patch` writes one line per decision. It is for measuring only; don't merge it.

```bash
git apply scripts/baseline-profile/decision-probe.patch
scripts/baseline-v1 --out "$PWD/build/baseline/probe" --threads 4 --sets tail \
  --jvm-args="-Dargentum.probe=$PWD/build/decisions.csv"
scripts/baseline-profile/decisions.py build/decisions.csv 10      # the last 10 games are the tail set
git apply -R scripts/baseline-profile/decision-probe.patch
```
