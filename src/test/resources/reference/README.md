# Reference files

Written once by an earlier Python implementation of this study (numpy 2.5.4, scipy 1.18.1, pymoo 0.6.2), from
fixed seeds. The Java tests read them as inputs and expected values; nothing here is rebuilt by the Java code.
Durations and efforts are in business days; NaN and infinity are written as null.

## Files

- `instances/<label>-<benchmark>-run<run>.json`: a built instance (labels small, medium, large and overwork) with
  its structure, skills, experience, salaries and bound issues; plans as E x T integer levels 0..7 (dedication =
  level / 7): `random`, `sparse` (some unstaffed tasks and missing skills), `all-zero`, `all-full-time` and `front`
  (the first plan of a short NSGA-II front); and `cases`, each with its S x T `efforts` (`estimates` and `observed`,
  S = 1; `scenarios`, S = 6, the first scenarios of the probabilistic approach), the P x S `cost` and
  `duration` and the P x 2 `violations` (unstaffed tasks, missing skills).
- `statistics.json`: `wilcoxon` (x, y, n, differing, statistic and two-sided p of
  `scipy.stats.wilcoxon(x - y, zero_method="wilcox")`, default method), `holm` (p with nulls, adjusted),
  `a12` (baseline, other, lower_is_better, a12) and `quantiles` (values, probabilities, numpy linear quantiles).
- `seeds.json`: parts and seed, the first 4 bytes little-endian of the SHA-256 of the parts joined by U+001F.
