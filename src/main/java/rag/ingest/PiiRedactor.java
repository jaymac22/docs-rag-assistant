package rag.ingest;

import java.util.regex.Pattern;

/**
 * Masks common PII before text is embedded or sent to a model provider.
 * Deliberately conservative: it masks obvious patterns rather than trying to be clever.
 */
public final class PiiRedactor {

    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    private static final Pattern SSN = Pattern.compile("\\b\\d{3}-\\d{2}-\\d{4}\\b");
    private static final Pattern CARD = Pattern.compile("\\b(?:\\d[ -]?){13,16}\\b");
    private static final Pattern PHONE = Pattern.compile("(?<!\\d)(?:\\+?1[ .-]?)?\\(?\\d{3}\\)?[ .-]\\d{3}[ .-]\\d{4}(?!\\d)");

    private PiiRedactor() {
    }

    public static String redact(String text) {
        String out = EMAIL.matcher(text).replaceAll("[EMAIL]");
        out = SSN.matcher(out).replaceAll("[SSN]");
        out = CARD.matcher(out).replaceAll("[CARD]");
        return PHONE.matcher(out).replaceAll("[PHONE]");
    }
}
