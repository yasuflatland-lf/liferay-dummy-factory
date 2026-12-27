package com.liferay.support.tools.service.datalist;

import com.liferay.message.boards.model.MBMessage;
import com.liferay.message.boards.model.MBThread;
import com.liferay.message.boards.service.MBCategoryLocalService;
import com.liferay.message.boards.service.MBMessageLocalService;
import com.liferay.message.boards.service.MBThreadLocalService;
import com.liferay.portal.kernel.dao.orm.QueryUtil;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.GroupConstants;
import com.liferay.portal.kernel.service.GroupLocalService;
import com.liferay.portal.kernel.workflow.WorkflowConstants;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class MBThreadsDataListProviderTest extends DataListProviderTestSupport {

	@Test
	public void ownGroupListsThreads() throws Exception {
		inject(
			_provider, "_groupLocalService",
			proxy(GroupLocalService.class, UNEXPECTED));

		_assertThreads(20);
	}

	@Test
	public void foreignGroupIsRejectedBeforeAnyQuery() throws Exception {
		inject(
			_provider, "_groupLocalService",
			proxy(GroupLocalService.class, UNEXPECTED));
		inject(
			_provider, "_mbCategoryLocalService",
			proxy(MBCategoryLocalService.class, UNEXPECTED));
		inject(
			_provider, "_mbMessageLocalService",
			proxy(MBMessageLocalService.class, UNEXPECTED));
		inject(
			_provider, "_mbThreadLocalService",
			proxy(MBThreadLocalService.class, UNEXPECTED));

		assertForeignGroupRejected(_provider);
	}

	@Test
	public void zeroGroupListsCompanyThreadsWithoutGroupLookup()
		throws Exception {

		inject(
			_provider, "_groupLocalService",
			proxy(
				GroupLocalService.class,
				(proxy, method, args) -> {
					assertEquals("getGroups", method.getName());
					assertArrayEquals(
						new Object[] {
							10L, GroupConstants.DEFAULT_PARENT_GROUP_ID, true
						},
						args);

					return List.of(
						TestModelProxyUtil.proxy(
							Group.class, Map.of("getGroupId", 20L)));
				}));

		_assertThreads(0);
	}

	private void _assertThreads(long groupId) throws Exception {
		inject(
			_provider, "_mbThreadLocalService",
			proxy(
				MBThreadLocalService.class,
				(proxy, method, args) -> {
					assertEquals("getThreads", method.getName());
					assertArrayEquals(
						new Object[] {
							20L, 0L, WorkflowConstants.STATUS_ANY,
							QueryUtil.ALL_POS, QueryUtil.ALL_POS
						},
						args);

					return List.of(
						TestModelProxyUtil.proxy(
							MBThread.class,
							Map.of("getThreadId", 30L, "getRootMessageId", 40L)));
				}));
		inject(
			_provider, "_mbCategoryLocalService",
			proxy(
				MBCategoryLocalService.class,
				(proxy, method, args) -> {
					assertEquals("getCategories", method.getName());
					assertArrayEquals(new Object[] {20L}, args);

					return List.of();
				}));
		inject(
			_provider, "_mbMessageLocalService",
			proxy(
				MBMessageLocalService.class,
				(proxy, method, args) -> {
					assertEquals("getMessage", method.getName());
					assertArrayEquals(new Object[] {40L}, args);

					return TestModelProxyUtil.proxy(
						MBMessage.class, Map.of("getSubject", "Welcome"));
				}));

		JSONArray options = groupOptions(_provider, groupId);

		assertEquals(1, options.length());
		assertOption(options, 0, "Welcome", "30");
	}

	private final MBThreadsDataListProvider _provider =
		new MBThreadsDataListProvider();

}
