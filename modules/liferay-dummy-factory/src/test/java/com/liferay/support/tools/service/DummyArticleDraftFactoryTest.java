package com.liferay.support.tools.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.liferay.support.tools.constants.LDFPortletKeys;
import com.liferay.support.tools.utils.RandomizeContentGenerator;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DummyArticleDraftFactoryTest extends ArticleDraftFactoryTestSupport {

	@ParameterizedTest
	@CsvSource({"1, 0, Random", "3, 0, Random 1", "3, 1, Random 2"})
	void usesGeneratedTitleAndBodyWithMergedLinks(
			int count, int index, String expectedTitle)
		throws Exception {

		WebContentBatchSpec spec = new WebContentBatchSpec(
			new BatchSpec(count, "Base"), new long[] {20L}, 0L, new String[0],
			true, true, WebContentMode.DUMMY, "unused", 7, 4, 2, "https://user/a",
			0L, 0L, AssetTagNames.EMPTY);
		ArticleDraftFactory factory = new DummyArticleDraftFactory(
			journalUtils("generated body"), new _Generator(),
			request -> {
				assertEquals(1, request.count());

				return List.of("https://fake/b");
			},
			20L, siteLocales, siteStructure, spec);

		assertEquals(
			new ArticleDraft(
				Map.of(Locale.JAPAN, expectedTitle), Map.of(Locale.JAPAN, "Base"),
				"body XML", 40L, LDFPortletKeys.DDM_STRUCTURE_KEY,
				LDFPortletKeys.DDM_STRUCTURE_KEY),
			factory.draft("Ignored title", index));
	}

	private static class _Generator extends RandomizeContentGenerator {

		@Override
		public String generateRandomContents(
			String language, int paragraphs, int amount, String links) {

			assertEquals("ja", language);
			assertEquals(4, paragraphs);
			assertEquals(2, amount);
			assertEquals(
				"https://user/a" + LDFPortletKeys.EOL + "https://fake/b", links);

			return "generated body";
		}

		@Override
		public String generateRandomTitleString(String language, int words) {
			assertEquals("ja", language);
			assertEquals(7, words);

			return "Random";
		}

	}

}
