# Reference values

Inputs and expected values for the Java tests, computed with numpy, scipy and pymoo from fixed
seeds.

- `instances/`: four built instances, each with a few plans and the cost, duration and violations
  computed for them.
- `statistics.json`: Wilcoxon, Holm, A12 and quantile cases computed with scipy and numpy.
- `seeds.json`: seeds and the parts they are derived from.

Durations are in business days; NaN and infinity are written as null.
