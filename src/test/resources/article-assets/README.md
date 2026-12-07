# Article assets from an earlier implementation

`study/`: the study's CSVs as an earlier Python implementation of this study wrote them, with the regression's
old name `tcc` replaced by `regression`. `study-typical-run.csv` is the exception: three hand-made rows with the
columns `analyse` writes, so that `article-assets` finds every CSV it reads. `python/`: the four tables that
implementation wrote from them, with the captions updated to the article's current wording and the probabilistic row removed, since the
article leaves that approach out. `ArticleAssetsTest`
checks that `article-assets` writes the same tables from the same CSVs.
