package rag.unit;

import rag.answer.CitationParser;
import rag.ingest.PiiRedactor;
import rag.retrieval.TestAccess;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TextUtilitiesTest {

    @Test
    void citationParserKeepsOrderAndDropsOutOfRangeNumbers() {
        assertThat(CitationParser.citedIndexes("Yes [2]. Also [1][2] and [9].", 3)).containsExactly(1, 0);
        assertThat(CitationParser.citedIndexes("No citations here", 3)).isEmpty();
        assertThat(CitationParser.citedIndexes(null, 3)).isEmpty();
    }

    @Test
    void redactorMasksEmailsPhonesSsnsAndCardNumbers() {
        String raw = "Call Dana at (555) 010-2000 or dana.r@example.com. SSN 123-45-6789, card 4111 1111 1111 1111.";
        String clean = PiiRedactor.redact(raw);
        assertThat(clean)
                .contains("[PHONE]", "[EMAIL]", "[SSN]", "[CARD]")
                .doesNotContain("555", "example.com", "6789", "4111");
    }

    @Test
    void redactorLeavesOrdinaryNumbersAlone() {
        String text = "Towing is covered up to 15 miles; limits of $100,000 per person in 2026.";
        assertThat(PiiRedactor.redact(text)).isEqualTo(text);
    }

    @Test
    void vectorLiteralIsPgvectorCompatible() {
        assertThat(TestAccess.vectorLiteral(new float[]{0.5f, -1.0f, 0.25f})).isEqualTo("[0.5,-1.0,0.25]");
    }
}
