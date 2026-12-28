package com.liferay.support.tools.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.liferay.dynamic.data.mapping.model.DDMStructure;
import com.liferay.support.tools.utils.JournalUtils;

import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.Test;

class StructureTemplateArticleDraftFactoryTest
	extends ArticleDraftFactoryTestSupport {

	@Test
	void usesResolvedStructureAndTemplateWithDisplayTitle() throws Exception {
		WebContentBatchSpec spec = new WebContentBatchSpec(
			new BatchSpec(2, "Base"), new long[] {20L}, 0L, new String[0],
			true, true, WebContentMode.STRUCTURE_TEMPLATE, "", 0, 0, 0, "",
			30L, 50L, AssetTagNames.EMPTY);
		JournalUtils journalUtils = new JournalUtils() {

			@Override
			public String buildFields(
				long groupId, DDMStructure structure, String[] locales) {

				assertEquals(20L, groupId);
				assertArrayEquals(new String[] {"ja_JP", "en_US"}, locales);
				assertSame(siteStructure, structure);

				return "structure XML";
			}

		};
		ArticleDraftFactory factory = new StructureTemplateArticleDraftFactory(
			journalUtils, 20L, siteLocales, siteStructure, "summary", spec);

		assertEquals(
			new ArticleDraft(
				Map.of(Locale.JAPAN, "Display 2"), Map.of(Locale.JAPAN, "Base"),
				"structure XML", 40L, "news", "summary"),
			factory.draft("Display 2", 1));
	}

}
