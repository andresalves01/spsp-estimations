# Reference values

Written once by an earlier Python version of this code (numpy, scipy and pymoo), from fixed seeds.
The Java tests read them as inputs and expected values.

- `instances/`: four built instances, each with a few plans and the cost, duration and violations
  computed for them.
- `statistics.json`: Wilcoxon, Holm, A12 and quantile cases computed with scipy and numpy.
- `seeds.json`: seeds and the parts they are derived from.

Durations are in business days; NaN and infinity are written as null.
