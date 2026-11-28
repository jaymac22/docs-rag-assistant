package rag.answer;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Extracts the source numbers a model actually cited, ignoring out-of-range references. */
public final class CitationParser {

    private static final Pattern CITATION = Pattern.compile("\\[(\\d{1,2})]");

    private CitationParser() {
    }

    /** @return zero-based source indexes in order of first citation */
    public static Set<Integer> citedIndexes(String answer, int sourceCount) {
        Set<Integer> cited = new LinkedHashSet<>();
        Matcher m = CITATION.matcher(answer == null ? "" : answer);
        while (m.find()) {
            int n = Integer.parseInt(m.group(1));
            if (n >= 1 && n <= sourceCount) {
                cited.add(n - 1);
            }
        }
        return cited;
    }
}
