# Course article (Portuguese, SBC template)

- `main.tex`, `refs.bib`: the article. `sbc-template.sty` and `sbc.bst` are the official SBC LaTeX template
  (downloaded 2026-11-28 from sbc.org.br, `modelosparapublicaodeartigos.zip`).
- `generated/`: tables and figures in Portuguese, built from the study's CSVs only, from the repo root:
  `./gradlew installDist && build/install/spsp/bin/spsp article-assets` (options `--results DIR`, default
  `results/study-analysis/`, written by `spsp analyse`; and `--out DIR`, default `article/generated/`). The tables
  are `\input`; the two figures are drawn by pgfplots from CSVs: `curva.tex` from `curva-constante.csv` and
  `curva-pontos.csv`, and `fronteira.tex`, one run's fronts, from the three `fronteira-*.csv`.
- Build: `cd article && latexmk -pdf main.tex`.
