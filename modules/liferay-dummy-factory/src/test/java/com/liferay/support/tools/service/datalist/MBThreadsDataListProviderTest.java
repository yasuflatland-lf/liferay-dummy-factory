package com.liferay.support.tools.service.datalist;

import com.liferay.message.boards.constants.MBCategoryConstants;
import com.liferay.message.boards.model.MBThread;
import com.liferay.message.boards.service.MBThreadLocalService;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class MBThreadsDataListProviderTest extends DataListProviderTestSupport {

	@Test
	public void ownGroupListsThreads() throws Exception {
		_assertThreads(20, 20);

		assertEquals(
			List.of(
				"dynamicQuery()", "eq companyId 10", "add", "eq groupId 20",
				"add",
				"ne categoryId " + MBCategoryConstants.DISCUSSION_CATEGORY_ID,
				"add", "desc priority", "addOrder", "desc lastPostDate",
				"addOrder", "dynamicQuery"),
			queryCalls);
	}

	@Test
	public void foreignGroupIsRejectedBeforeAnyQuery() throws Exception {
		inject(
			_provider, "_mbThreadLocalService",
			proxy(MBThreadLocalService.class, UNEXPECTED));

		assertForeignGroupRejected(_provider);
	}

	@Test
	public void zeroGroupIncludesChildSiteThreadsWithoutGroupLookup()
		throws Exception {

		long childSiteId = 22L;

		_assertThreads(0, childSiteId);

		assertEquals(
			List.of(
				"dynamicQuery()", "eq companyId 10", "add",
				"ne categoryId " + MBCategoryConstants.DISCUSSION_CATEGORY_ID,
				"add", "desc priority", "addOrder", "desc lastPostDate",
				"addOrder", "dynamicQuery"),
			queryCalls);
	}

	private void _assertThreads(long groupId, long secondGroupId)
		throws Exception {

		inject(
			_provider, "_mbThreadLocalService",
			queryService(
				MBThreadLocalService.class,
				() -> List.of(
					_thread(20, 30, "Welcome"),
					_thread(secondGroupId, 31, "Announcements"))));

		JSONArray options = groupOptions(_provider, groupId);

		assertEquals(2, options.length());
		assertOption(options, 0, "Welcome", "30");
		assertOption(options, 1, "Announcements", "31");
	}

	private MBThread _thread(long groupId, long threadId, String title) {
		return TestModelProxyUtil.proxy(
			MBThread.class,
			Map.of(
				"getGroupId", groupId, "getThreadId", threadId, "getTitle",
				title));
	}

	private final MBThreadsDataListProvider _provider =
		new MBThreadsDataListProvider();

}
