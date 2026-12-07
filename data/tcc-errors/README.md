# Error factors from the TCC

Copied on 2026-11-25 from `~/Desktop/puc/thesis/tcc/scratch/revisao-hayala/runs/10-point-in-time-clusters/`,
the run behind the revised article (second opening of the external test, 22/11/2026).
TCC code: commit 258607f, whose tree matches `main` 0fb925a.

| File | Source | Rows | sha256 |
|---|---|---:|---|
| `similarity-inner-predictions.tsv` | `inner-report/` | 697 | `8c5415fd…e2ff` |
| `similarity-test-predictions.tsv` | `test-report/` | 996 | `8d07b408…fbc0` |
| `experience.tsv` | `first-commit-matrix.tsv` | 1399 | `1a9c8808…2040` |
| `analogy.tsv` | `augmented-matrix.tsv` | 1693 | `4c5ee8d8…4132` |

The inner file is the inner validation set; it feeds the optimiser. The test file is the temporal test set; it is
the judging distribution. Error factor of one issue = `observed_business_days / <estimator column>`.

## How the TCC produced the predictions

Checked on 2026-11-28 in the TCC code (commit 258607f, `app/issues/model/Fitting.java` and the run's `test.log`).

- **Inner file (697 issues, 73 source projects).** These are the inner validation issues, scored by the inner
  models. The inner models were fitted on the inner fitting issues only, which are earlier in time: a row that fits
  is never scored (`Fitting.sides`). So the labels of these 697 issues did not enter the fit of the predictions that
  calibrate the factors.
  - The model's hyperparameters were chosen on this same inner validation: alpha, lambda, the similarity medians' n
    and k, and the tail cut. The error factors may therefore be slightly optimistic.
- **Test file (996 issues, 76 source projects).** These are the outer test issues, scored by the outer models,
  refitted on the whole training side, with the inner issues included.
  - The study's factors come from the inner models' errors and are applied to the outer models' estimates. The TCC
    does the same for its own prediction intervals: the outer models take the factors the inner models calibrated
    (same-model calibration, `same-model-calibration/`).
- **MAE.** On all 996 test issues, the Início linear model has MAE 3.721 business days and the global median 3.759.
  The TCC's `test.log` also reports tables over 985 and 965 issues (the usual flow and a narrower reading), whose
  values differ. This study always uses all 996.
- Together, the two files hold 85 source projects.

Columns: `id, key, project, observed_business_days`, then one column per estimator (`global_median`,
`project_median`, `analogy_estimate`, `own_with_similarity_before_pressure[_forest]`, `alzubaidi_start[_forest]`,
`kikas_start[_forest]`, `own_retrospective[_forest]`, `own_retrospective_with_discussion[_forest]`,
`kikas_retrospective[_forest]`).

## Experience values

`experience.tsv` (copied on 2026-11-26, same run and TCC commit as above) holds the executor's total LoC at issue
start, the pool each employee's experience is drawn from. It is column `A09_exec_loc_tot` of the run's
`first-commit-matrix.tsv` (3322 rows, sha256 `305db9e8…5937`), restricted to the study's 1693 issues (the 697 + 996
ids of the two files above) with missing values dropped (294 issues, those with `A09_exec_loc_tot_ausente = 1`),
leaving 1399 rows in the matrix's order. Columns: `id, key, project, A09_exec_loc_tot` (integer LoC; `key` and
`project` are the matrix's `chave` and `projeto`). Values range 0 to 5,926,790 with median 53,624 (45 zeros); over the
whole matrix the median is about 56k.

Full sha256: `1a9c8808ba202c1691e833bcd29ce7b4368698a4054af482b4d08be04ddc2040`.

## Analogy base guess

`analogy.tsv` (copied on 2026-11-27, same run and TCC commit as above, the commit named in the run's
`source-commit.txt`) holds the analogy base guess: column `embedding_median_5_inner` of the run's
`augmented-matrix.tsv` (3322 rows, sha256 `09182290…afc8`), the median observed duration of the 5 closest earlier
issues by description embedding, point in time. It is restricted to the study's 1693 issues (the 697 + 996 ids of
the two prediction files), in the matrix's order, values copied verbatim. Columns: `id, key, project,
embedding_median_5_inner` (business days; `key` and `project` are the matrix's `chave` and `projeto`).

The value is missing (empty cell) for 162 issues with no earlier neighbour: 80 training and 82 test issues. The data
loader fills them with the training median (5 days), as the TCC does. Present values are whole days from 1 to 31.
The TCC's own `analogy_estimate` column in the prediction files holds 5.0 for every training issue, which is why this
column is copied instead.

Full sha256: `4c5ee8d8927461c73d22b9c3715efc6dde00d73373c8e45d16a3c75e01834132`.
