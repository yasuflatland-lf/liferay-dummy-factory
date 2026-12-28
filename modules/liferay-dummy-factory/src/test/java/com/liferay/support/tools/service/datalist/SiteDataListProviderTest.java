package com.liferay.support.tools.service.datalist;

import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.GroupConstants;
import com.liferay.portal.kernel.service.GroupLocalService;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class SiteDataListProviderTest extends DataListProviderTestSupport {

	@Test
	public void listsDescriptivePathsInCaseInsensitiveOrder() throws Exception {
		long root = GroupConstants.DEFAULT_PARENT_GROUP_ID;

		JSONArray options = _options(
			() -> List.of(
				_site(32, 31, "Europe"), _site(33, root, "Support"),
				_site(31, 30, "Sales"), _site(30, root, "intranet")));

		assertEquals(4, options.length());
		assertOption(options, 0, "intranet", "30");
		assertOption(options, 1, "intranet / Sales", "31");
		assertOption(options, 2, "intranet / Sales / Europe", "32");
		assertOption(options, 3, "Support", "33");
	}

	@Test
	public void excludesInactiveAndStagingSitesButKeepsActiveChild()
		throws Exception {

		long root = GroupConstants.DEFAULT_PARENT_GROUP_ID;

		JSONArray options = _options(
			() -> List.of(
				_site(30, root, "Archive", false, false),
				_site(31, 30, "Reports"),
				_site(32, root, "Staging", true, true)));

		assertEquals(1, options.length());
		assertOption(options, 0, "Archive / Reports", "31");
	}

	@Test
	public void excludesSitesWithMissingParentOrGrandparent() throws Exception {
		JSONArray options = _options(
			() -> List.of(
				_site(30, 99, "Missing parent"),
				_site(31, 30, "Missing grandparent")));

		assertEquals(0, options.length());
	}

	@Test
	public void fallsBackToNameForSiteAndAncestor() throws Exception {
		long root = GroupConstants.DEFAULT_PARENT_GROUP_ID;

		Group parent = proxy(
			Group.class,
			(proxy, method, args) -> switch (method.getName()) {
				case "getGroupId" -> 30L;
				case "getParentGroupId" -> root;
				case "isActive" -> true;
				case "isStagingGroup" -> false;
				case "getDescriptiveName" -> throw new PortalException();
				case "getName" -> "Intranet";
				default -> throw new AssertionError(method);
			});

		JSONArray options = _options(
			() -> List.of(parent, _site(31, 30, "Sales")));

		assertEquals(2, options.length());
		assertOption(options, 0, "Intranet", "30");
		assertOption(options, 1, "Intranet / Sales", "31");
	}

	@Test
	public void resolvesSharedParentNameOnce() throws Exception {
		long root = GroupConstants.DEFAULT_PARENT_GROUP_ID;
		AtomicInteger calls = new AtomicInteger();

		Group parent = proxy(
			Group.class,
			(proxy, method, args) -> switch (method.getName()) {
				case "getGroupId" -> 30L;
				case "getParentGroupId" -> root;
				case "isActive" -> true;
				case "isStagingGroup" -> false;
				case "getDescriptiveName" -> {
					calls.incrementAndGet();

					yield "Intranet";
				}
				default -> throw new AssertionError(method);
			});

		JSONArray options = _options(
			() -> List.of(
				parent, _site(31, 30, "Sales"), _site(32, 30, "Support")));

		assertEquals(3, options.length());
		assertOption(options, 0, "Intranet", "30");
		assertOption(options, 1, "Intranet / Sales", "31");
		assertOption(options, 2, "Intranet / Support", "32");
		assertEquals(1, calls.get());
	}

	@Test
	public void propagatesGroupQueryFailure() throws Exception {
		RuntimeException failure = new RuntimeException("Query failed");

		_stubGroups(
			() -> {
				throw failure;
			});

		assertSame(
			failure,
			assertThrows(
				RuntimeException.class, () -> _provider.getOptions(10L, "sites")));
		assertEquals(List.of("getGroups"), queryCalls);
	}

	private JSONArray _options(Supplier<List<Group>> groups) throws Exception {
		_stubGroups(groups);

		JSONArray options = _provider.getOptions(10L, "sites");

		assertEquals(List.of("getGroups"), queryCalls);

		return options;
	}

	private void _stubGroups(Supplier<List<Group>> groups) throws Exception {
		inject(
			_provider, "_groupLocalService",
			proxy(
				GroupLocalService.class,
				(proxy, method, args) -> {
					assertEquals("getGroups", method.getName());
					assertArrayEquals(
						new Object[] {
							10L, (long)GroupConstants.ANY_PARENT_GROUP_ID, true
						},
						args);
					queryCalls.add(method.getName());

					return groups.get();
				}));
	}

	private Group _site(long groupId, long parentGroupId, String label) {
		return _site(groupId, parentGroupId, label, true, false);
	}

	private Group _site(
		long groupId, long parentGroupId, String label, boolean active,
		boolean staging) {

		return TestModelProxyUtil.proxy(
			Group.class,
			Map.of(
				"getGroupId", groupId, "getParentGroupId", parentGroupId,
				"getDescriptiveName", label, "getName", "Raw " + label,
				"isActive", active, "isStagingGroup", staging));
	}

	private final SiteDataListProvider _provider = new SiteDataListProvider();

}
