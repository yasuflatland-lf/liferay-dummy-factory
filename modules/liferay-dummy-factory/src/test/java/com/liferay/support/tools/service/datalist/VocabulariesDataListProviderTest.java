package com.liferay.support.tools.service.datalist;

import com.liferay.asset.kernel.model.AssetVocabulary;
import com.liferay.asset.kernel.service.AssetVocabularyLocalService;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class VocabulariesDataListProviderTest extends DataListProviderTestSupport {

	@Test
	public void ownGroupListsVocabularies() throws Exception {
		inject(
			_provider, "_assetVocabularyLocalService",
			proxy(
				AssetVocabularyLocalService.class,
				(proxy, method, args) -> {
					assertEquals("getGroupVocabularies", method.getName());
					assertArrayEquals(new Object[] {20L}, args);

					return List.of(
						TestModelProxyUtil.proxy(
							AssetVocabulary.class,
							Map.of("getTitle", "Topics", "getVocabularyId", 30L)));
				}));

		JSONArray options = groupOptions(_provider, 20);

		assertEquals(1, options.length());
		assertOption(options, 0, "Topics", "30");
	}

	@Test
	public void foreignGroupIsRejectedBeforeVocabularyQuery() throws Exception {
		inject(
			_provider, "_assetVocabularyLocalService",
			proxy(AssetVocabularyLocalService.class, UNEXPECTED));

		assertForeignGroupRejected(_provider);
	}

	@Test
	public void zeroGroupReturnsEmptyArrayWithoutQueries() throws Exception {
		inject(
			_provider, "_assetVocabularyLocalService",
			proxy(AssetVocabularyLocalService.class, UNEXPECTED));

		assertEquals(0, groupOptions(_provider, 0).length());
	}

	private final VocabulariesDataListProvider _provider =
		new VocabulariesDataListProvider();

}
