package com.liferay.support.tools.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.liferay.support.tools.constants.LDFPortletKeys;

import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.Test;

class SimpleArticleDraftFactoryTest extends ArticleDraftFactoryTestSupport {

	@Test
	void buildsFieldsFromBaseArticleAndUsesDisplayTitle() throws Exception {
		_assertDraft(
			new String[] {"ja_JP", "en_US"},
			Map.of(Locale.JAPAN, "Display 2", Locale.US, "Display 2"),
			Map.of(Locale.JAPAN, "Base", Locale.US, "Base"));
	}

	@Test
	void usesOnlyJapaneseForSingleLocale() throws Exception {
		_assertDraft(
			new String[] {"ja_JP"}, Map.of(Locale.JAPAN, "Display 2"),
			Map.of(Locale.JAPAN, "Base"));
	}

	private void _assertDraft(
			String[] locales, Map<Locale, String> titleMap,
			Map<Locale, String> descriptionMap)
		throws Exception {

		WebContentBatchSpec spec = new WebContentBatchSpec(
			new BatchSpec(2, "Base"), new long[] {20L}, 0L, new String[0],
			true, true, WebContentMode.SIMPLE, "article", 0, 0, 0, "", 0L, 0L,
			AssetTagNames.EMPTY);
		ArticleDraftFactory factory = new SimpleArticleDraftFactory(
			journalUtils("article", locales), 20L, locales, siteStructure, spec);

		assertEquals(
			new ArticleDraft(
				titleMap, descriptionMap, "body XML", 40L,
				LDFPortletKeys.DDM_STRUCTURE_KEY,
				LDFPortletKeys.DDM_STRUCTURE_KEY),
			factory.draft("Display 2", 1));
	}

}
