package com.liferay.support.tools.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.service.GroupLocalService;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

import java.lang.reflect.Proxy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class UserRoleTargetsTest {

	@Test
	void resolvesOrganizationsOnceAndKeepsSitesInInputOrder() throws Exception {
		UserRoleTargets targets = UserRoleTargets.resolve(
			_groups, 10L, _spec(new long[] {13, 12, 11}, true, true));

		assertEquals(List.of(113L, 111L, 33L, 31L), targets.siteRoleGroupIds());
		assertEquals(List.of(113L, 112L, 111L), targets.orgRoleGroupIds());
		assertEquals(List.of(113L, 112L, 111L, 33L, 32L, 31L), _lookups);
	}

	@Test
	void skipsGroupLookupsForOrganizationRolesOnly() throws Exception {
		UserRoleTargets targets = UserRoleTargets.resolve(
			_groups, 10L, _spec(new long[] {11}, false, true));

		assertEquals(List.of(), targets.siteRoleGroupIds());
		assertEquals(List.of(111L), targets.orgRoleGroupIds());
		assertEquals(List.of(111L), _lookups);
	}

	@Test
	void skipsOrganizationRolesForSiteRolesOnly() throws Exception {
		UserRoleTargets targets = UserRoleTargets.resolve(
			_groups, 10L, _spec(new long[] {11}, true, false));

		assertEquals(List.of(111L, 33L, 31L), targets.siteRoleGroupIds());
		assertEquals(List.of(), targets.orgRoleGroupIds());
	}

	@Test
	void skipsAllLookupsWithoutRoles() throws Exception {
		UserRoleTargets targets = UserRoleTargets.resolve(
			_groups, 10L, _spec(new long[] {11}, false, false));

		assertEquals(List.of(), targets.siteRoleGroupIds());
		assertEquals(List.of(), targets.orgRoleGroupIds());
		assertEquals(List.of(), _lookups);
	}

	@Test
	void rejectsMissingOrganization() {
		IllegalArgumentException error = assertThrows(
			IllegalArgumentException.class,
			() -> UserRoleTargets.resolve(_groups, 10L, _spec(null, false, true)));

		assertEquals("orgRoleIds requires organizationIds", error.getMessage());
	}

	@Test
	void rejectsMissingSite() {
		UserBatchSpec spec = _spec(new long[] {12}, true, false, new long[] {32});

		IllegalArgumentException error = assertThrows(
			IllegalArgumentException.class,
			() -> UserRoleTargets.resolve(_groups, 10L, spec));

		assertEquals(
			"siteRoleIds requires a site in groupIds or an organization " +
				"with a site in organizationIds",
			error.getMessage());
	}

	private UserBatchSpec _spec(long[] organizations, boolean site, boolean org) {
		return _spec(organizations, site, org, new long[] {33, 32, 31});
	}

	private UserBatchSpec _spec(
		long[] organizations, boolean site, boolean org, long[] groups) {

		return new UserBatchSpec(
			new BatchSpec(1, "user"), EmailDomain.of("example.com"), "test",
			true, "", organizations, null, null, site ? new long[] {21} : null,
			org ? new long[] {22} : null, false, "en_US", false, 0L, 0L, groups);
	}

	private final List<Long> _lookups = new ArrayList<>();
	private final GroupLocalService _groups =
		(GroupLocalService)Proxy.newProxyInstance(
			GroupLocalService.class.getClassLoader(),
			new Class<?>[] {GroupLocalService.class},
			(proxy, method, args) -> {
				long id;

				if (method.getName().equals("getOrganizationGroup")) {
					assertEquals(10L, args[0]);
					id = 100L + (long)args[1];
				}
				else {
					assertEquals("getGroup", method.getName());
					id = (long)args[0];
				}

				_lookups.add(id);

				return TestModelProxyUtil.proxy(
					Group.class, Map.of("getGroupId", id, "isSite", id % 2 != 0));
			});

}
