package app.kliq.lite.android.story;

import java.text.Normalizer;

final class ArabicSearch {
	private ArabicSearch() {}

	static String clean(String input) {
		return Normalizer.normalize(input, Normalizer.Form.NFKC)
				.replaceAll("[ـ\\u064B-\\u065F\\u0670\\u200B-\\u200F]", "")
				.replaceAll("[\\s\\p{Z}]+", " ").trim();
	}

	static String fold(String input) {
		return clean(input).replaceAll("[أإآٱ]", "ا").replace('ى', 'ي')
				.replace('ی', 'ي').replace('ک', 'ك');
	}
}
