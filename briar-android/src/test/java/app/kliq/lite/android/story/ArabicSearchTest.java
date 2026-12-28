package app.kliq.lite.android.story;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class ArabicSearchTest {
	@Test public void cleansWithoutLosingHamza() {
		assertEquals("أغنية عربية", ArabicSearch.clean("  أُغْنِـيَّة  عَرَبِيَّة\u200f "));
	}
	@Test public void foldsAlternativeSpellings() {
		assertEquals("الي اين", ArabicSearch.fold("إلى أین"));
	}
	@Test public void preservesMixedText() {
		assertEquals("ريمكس Live 2026", ArabicSearch.clean("ريمكس\tLive 2026"));
	}
}
