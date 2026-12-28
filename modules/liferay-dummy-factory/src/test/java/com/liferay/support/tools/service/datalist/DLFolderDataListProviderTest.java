package com.liferay.support.tools.service.datalist;

import com.liferay.document.library.kernel.model.DLFolder;
import com.liferay.document.library.kernel.model.DLFolderConstants;
import com.liferay.document.library.kernel.service.DLFolderLocalService;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.workflow.WorkflowConstants;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class DLFolderDataListProviderTest extends DataListProviderTestSupport {

	@Test
	public void ownGroupListsVisiblePathsInCaseInsensitiveOrder()
		throws Exception {

		long root = DLFolderConstants.DEFAULT_PARENT_FOLDER_ID;

		inject(
			_provider, "_dlFolderLocalService",
			queryService(
				DLFolderLocalService.class,
				() -> List.of(
					_folder(34, 31, "2024", false),
					_folder(35, 32, "Orphan child", false),
					_folder(31, 30, "Events", false),
					_folder(32, 99, "Missing parent", false),
					_folder(30, root, "Photos", false),
					_folder(33, root, "archive", true))));

		JSONArray options = _options(20);

		assertEquals(
			List.of(
				"dynamicQuery()", "eq groupId 20", "add", "eq hidden false",
				"add", "ne status " + WorkflowConstants.STATUS_IN_TRASH, "add",
				"dynamicQuery"),
			queryCalls);
		assertEquals(5, options.length());
		assertOption(options, 0, "ルートフォルダ", "0");
		assertOption(options, 1, "archive", "33");
		assertOption(options, 2, "Photos", "30");
		assertOption(options, 3, "Photos/Events", "31");
		assertOption(options, 4, "Photos/Events/2024", "34");
	}

	@Test
	public void propagatesFolderQueryFailure() throws Exception {
		RuntimeException failure = new RuntimeException("Query failed");

		inject(
			_provider, "_dlFolderLocalService",
			queryService(
				DLFolderLocalService.class,
				() -> {
					throw failure;
				}));

		assertSame(
			failure, assertThrows(RuntimeException.class, () -> _options(20)));
	}

	@Test
	public void foreignGroupIsRejectedBeforeFolderQuery() throws Exception {
		inject(
			_provider, "_dlFolderLocalService",
			proxy(DLFolderLocalService.class, UNEXPECTED));

		assertForeignGroupRejected(() -> _options(21));
	}

	@Test
	public void zeroGroupListsOnlyRootWithoutQueries() throws Exception {
		inject(
			_provider, "_dlFolderLocalService",
			proxy(DLFolderLocalService.class, UNEXPECTED));

		JSONArray options = _options(0);

		assertEquals(1, options.length());
		assertOption(options, 0, "ルートフォルダ", "0");
	}

	@Test
	public void noRequestReturnsNoOptions() throws Exception {
		assertEquals(0, _provider.getOptions(10L, "folders").length());
	}

	private DLFolder _folder(
		long folderId, long parentFolderId, String name, boolean mountPoint) {

		return TestModelProxyUtil.proxy(
			DLFolder.class,
			Map.of(
				"getFolderId", folderId, "getParentFolderId", parentFolderId,
				"getName", name, "isMountPoint", mountPoint));
	}

	private JSONArray _options(long groupId) throws Exception {
		return localizedGroupOptions(
			_provider, groupId, "root-folder", "ルートフォルダ");
	}

	private final DLFolderDataListProvider _provider =
		new DLFolderDataListProvider();

}
