package com.liferay.support.tools.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.liferay.dynamic.data.mapping.model.DDMFormField;
import com.liferay.dynamic.data.mapping.model.DDMStructure;
import com.liferay.support.tools.utils.JournalUtils;

import java.io.Serializable;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.Test;

class StructureTemplateArticleDraftFactoryTest
	extends ArticleDraftFactoryTestSupport {

	@Test
	void usesResolvedStructureAndTemplateWithDisplayTitle() throws Exception {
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
			String[] siteLocales, Map<Locale, String> titleMap,
			Map<Locale, String> descriptionMap)
		throws Exception {

		WebContentBatchSpec spec = new WebContentBatchSpec(
			new BatchSpec(2, "Base"), new long[] {20L}, 0L, new String[0],
			true, true, WebContentMode.STRUCTURE_TEMPLATE, "", 0, 0, 0, "",
			30L, 50L, AssetTagNames.EMPTY);
		String[] expectedLocales = siteLocales.clone();
		JournalUtils journalUtils = new JournalUtils() {

			@Override
			public String buildFields(
				long groupId, DDMStructure structure, String[] locales,
				Map<String, Serializable> values) {

				assertEquals(20L, groupId);
				assertArrayEquals(expectedLocales, locales);
				assertSame(siteStructure, structure);
				assertEquals(Map.of("Heading", "Display 2"), values);

				return "structure XML";
			}

		};
		DDMFormField heading = new DDMFormField("Heading", "text");

		heading.setDataType("string");
		heading.setRequired(true);

		ArticleDraftFactory factory = new StructureTemplateArticleDraftFactory(
			journalUtils, 20L, siteLocales, siteStructure, "summary", spec,
			new StructureFieldValues(40L, List.of(heading)));

		assertEquals(
			new ArticleDraft(
				titleMap, descriptionMap, "structure XML", 40L, "news",
				"summary"),
			factory.draft("Display 2", 1));
	}

}
