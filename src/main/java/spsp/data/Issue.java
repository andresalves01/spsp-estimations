package spsp.data;

/**
 * One TCC issue, training or test, with its observed duration and the base guesses the study
 * reads. Durations are business days, read as days of one person full time.
 *
 * @param id the issue's SmartSHARK id
 * @param key the Jira key, such as {@code ZOOKEEPER-2141}
 * @param project the source project, such as {@code zookeeper}
 * @param issueType the Jira type, such as {@code Bug} ({@code issue-types.tsv})
 * @param estimate the regression base guess: the TCC model's estimate, column {@code
 *     own_with_similarity_before_pressure} (the Início linear model)
 * @param analogy the analogy base guess, column {@code embedding_median_5_inner} of {@code
 *     analogy.tsv}, or the training median where the TCC has none
 * @param observed the observed duration, column {@code observed_business_days}
 */
public record Issue(
    String id,
    String key,
    String project,
    String issueType,
    double estimate,
    double analogy,
    double observed) {}
