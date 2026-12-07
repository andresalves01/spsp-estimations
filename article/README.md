# Artigo

`main.tex` e `refs.bib` são o artigo; `sbc-template.sty` e `sbc.bst` são o template da SBC.

As tabelas e as figuras ficam em `generated/`. Elas são escritas pelo `spsp article-assets` a partir dos CSVs que o `spsp analyse` gera. Para compilar:

```bash
cd article && latexmk -pdf main.tex
```
