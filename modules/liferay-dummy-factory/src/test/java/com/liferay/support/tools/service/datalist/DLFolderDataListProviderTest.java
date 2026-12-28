package com.liferay.support.tools.service.datalist;

import com.liferay.document.library.kernel.model.DLFolder;
import com.liferay.document.library.kernel.model.DLFolderConstants;
import com.liferay.document.library.kernel.service.DLFolderLocalService;
import com.liferay.portal.kernel.dao.orm.QueryUtil;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class DLFolderDataListProviderTest extends DataListProviderTestSupport {

	@Test
	public void ownGroupListsRootAndFolders() throws Exception {
		inject(
			_provider, "_dlFolderLocalService",
			proxy(
				DLFolderLocalService.class,
				(proxy, method, args) -> {
					assertEquals("getFolders", method.getName());
					assertArrayEquals(
						new Object[] {
							20L, DLFolderConstants.DEFAULT_PARENT_FOLDER_ID,
							QueryUtil.ALL_POS, QueryUtil.ALL_POS, null
						},
						args);

					return List.of(
						TestModelProxyUtil.proxy(
							DLFolder.class,
							Map.of("getName", "Photos", "getFolderId", 30L)));
				}));

		JSONArray options = groupOptions(_provider, 20);

		assertEquals(2, options.length());
		assertOption(options, 0, "Root Folder", "0");
		assertOption(options, 1, "Photos", "30");
	}

	@Test
	public void foreignGroupIsRejectedBeforeFolderQuery() throws Exception {
		inject(
			_provider, "_dlFolderLocalService",
			proxy(DLFolderLocalService.class, UNEXPECTED));

		assertForeignGroupRejected(_provider);
	}

	@Test
	public void zeroGroupListsOnlyRootWithoutQueries() throws Exception {
		inject(
			_provider, "_dlFolderLocalService",
			proxy(DLFolderLocalService.class, UNEXPECTED));

		JSONArray options = groupOptions(_provider, 0);

		assertEquals(1, options.length());
		assertOption(options, 0, "Root Folder", "0");
	}

	private final DLFolderDataListProvider _provider =
		new DLFolderDataListProvider();

}
