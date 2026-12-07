package spsp.data;

/**
 * One issue from the TCC, with its estimates and its observed duration, in business days.
 *
 * @param estimate the TCC's regression estimate (column {@code
 *     own_with_similarity_before_pressure})
 * @param analogy the analogy estimate, or the training median when there is none
 */
public record Issue(
    String id,
    String key,
    String project,
    String issueType,
    double estimate,
    double analogy,
    double observed) {}
