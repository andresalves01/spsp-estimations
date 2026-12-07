package spsp.cli;

import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;
import spsp.analysis.article.ArticleAssets;
import spsp.data.Repo;

/**
 * {@code spsp article-assets [--results DIR] [--out DIR]}: the article's Portuguese tables and
 * its figure's data, from the study's CSVs alone.
 */
final class ArticleAssetsCommand implements CommandRunner {

  @Override
  public void run(final Arguments arguments) throws Exception {
    final Path results = arguments.path("results").orElse(Repo.studyAnalysisDir());
    final Path out = arguments.path("out").orElse(Repo.root().resolve("article/generated"));
    final List<Path> written;
    try {
      written = ArticleAssets.write(results, out);
    } catch (final NoSuchFileException e) {
      throw new CommandFailedException(
          "article-assets: no " + e.getFile(),
          "the study's CSVs are written by: spsp analyse --out " + results);
    }
    System.out.println(
        "wrote "
            + written.stream().map(path -> path.getFileName().toString()).sorted().toList()
            + " in "
            + out);
  }
}
