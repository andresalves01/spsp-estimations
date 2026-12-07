# Málaga SPSP instances, group 1, shown in Chicano et al. (2011) Figs. 2–5

Four group-1 instances (`iT-EgS`), used only by the sanity check (`spsp sanity-check`), so that the
deterministic fronts can be compared with the figures of Chicano et al. (GECCO 2011) on the same instances. They are
not part of the experiment, which uses group 2 only. Fig. 6 shows a group-2 instance, `inst10-5-10-7.conf`, which
is already in `data/instances/`.

| File | Paper name | Figure |
|---|---|---|
| `inst30-15-5.conf` | i30-15g5 | 2 |
| `inst10-5-5.conf` | i10-5g5 | 3 |
| `inst20-15-10.conf` | i20-15g10 | 4 |
| `inst30-5-5.conf` | i30-5g5 | 5 |

Source: <https://tracer.lcc.uma.es/problems/psp/instances/>, downloaded 2026-11-26. Checksums: `SHA256SUMS`.

File name `inst{T}-{E}-{S}.conf`: T tasks, E employees, S skills in total, 2–3 skills per employee. Each file was
checked against its name (task, employee and skill counts; every employee has 2 or 3 skills). Same format as the
group-2 files.
