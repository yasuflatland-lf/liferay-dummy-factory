package com.liferay.support.tools.service;

import static com.liferay.support.tools.service.CreatorTestSupport.inject;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

public class CreatorCompanyScopeWiringTest {

	@Test
	public void blogsChecksRequiredGroupEvenWhenZero() throws Exception {
		for (long groupId : new long[] {20L, 0L}) {
			Call expected = new Call("group", "groupId", groupId);
			RecordingIds ids = new RecordingIds(expected);
			BlogsCreator creator = new BlogsCreator();

			inject(creator, "_companyScopedIds", ids);

			assertSame(
				ids._marker,
				assertThrows(
					IllegalArgumentException.class,
					() -> creator.create(
						30L, new BlogsBatchSpec(
							new BatchSpec(1, "blog"), groupId, "body", "", "",
							false, false, null), null)));
			assertEquals(List.of(expected), ids._calls);
			assertEquals(List.of(30L), ids._creatorUserIds);
		}
	}

	@Test
	public void organizationChecksParent() throws Exception {
		Call expected = new Call("organization", "parentOrganizationId", 20L);
		RecordingIds ids = new RecordingIds(expected);
		OrganizationCreator creator = new OrganizationCreator();

		inject(creator, "_companyScopedIds", ids);

		assertSame(
			ids._marker,
			assertThrows(
				IllegalArgumentException.class,
				() -> creator.create(30L, new BatchSpec(1, "org"), 20L, false, null)));
		assertEquals(List.of(expected), ids._calls);
		assertEquals(List.of(30L), ids._creatorUserIds);
	}

	@Test
	public void organizationSkipsZeroParent() throws Exception {
		RecordingIds ids = new RecordingIds(null);
		OrganizationCreator creator = new OrganizationCreator();

		inject(creator, "_companyScopedIds", ids);

		// A null batch stops execution immediately after the ID checks.
		assertThrows(
			NullPointerException.class,
			() -> creator.create(30L, null, 0L, false, null));
		assertEquals(List.of(), ids._calls);
		assertEquals(List.of(), ids._creatorUserIds);
	}

	@Test
	public void siteChecksParentAndAllTemplates() throws Exception {
		Call last = new Call("layoutSetPrototype", "privateLayoutSetPrototypeId", 23L);
		RecordingIds ids = new RecordingIds(last);
		SiteCreator creator = new SiteCreator();

		inject(creator, "_companyScopedIds", ids);

		assertSame(
			ids._marker,
			assertThrows(
				IllegalArgumentException.class,
				() -> creator.create(
					30L, 10L, new BatchSpec(1, "site"), SiteMembershipType.OPEN,
					20L, 21L, true, false, true, "", 22L, 23L, null)));
		assertEquals(
			List.of(
				new Call("group", "parentGroupId", 20L),
				new Call("layoutSetPrototype", "siteTemplateId", 21L),
				new Call("layoutSetPrototype", "publicLayoutSetPrototypeId", 22L),
				last),
			ids._calls);
	}

	@Test
	public void siteSkipsZeroParentAndTemplates() throws Exception {
		RecordingIds ids = new RecordingIds(null);
		SiteCreator creator = new SiteCreator();

		inject(creator, "_companyScopedIds", ids);

		assertThrows(
			NullPointerException.class,
			() -> creator.create(
				30L, 10L, null, SiteMembershipType.OPEN, 0L, 0L,
				true, false, true, "", 0L, 0L, null));
		assertEquals(List.of(), ids._calls);
	}

	@Test
	public void userChecksMembershipsAndPersonalSiteTemplates() throws Exception {
		Call last = new Call("layoutSetPrototype", "privateLayoutSetPrototypeId", 27L);
		RecordingIds ids = new RecordingIds(last);
		UserCreator creator = new UserCreator();

		inject(creator, "_companyScopedIds", ids);

		assertSame(
			ids._marker,
			assertThrows(
				IllegalArgumentException.class,
				() -> creator.create(30L, 10L, _userSpec(26L, 27L), null)));
		List<Call> expected = new ArrayList<>(_memberships());

		expected.add(new Call("layoutSetPrototype", "publicLayoutSetPrototypeId", 26L));
		expected.add(last);
		assertEquals(expected, ids._calls);
	}

	@Test
	public void userSkipsZeroTemplatesButChecksEveryMembershipId() throws Exception {
		RecordingIds ids = new RecordingIds(null);
		UserCreator creator = new UserCreator();

		inject(creator, "_companyScopedIds", ids);

		assertThrows(
			NullPointerException.class,
			() -> creator.create(30L, 10L, _userSpec(0L, 0L), null));
		assertEquals(_memberships(), ids._calls);
	}

	private static List<Call> _memberships() {
		return List.of(
			new Call("organization", "organizationIds", 20L),
			new Call("organization", "organizationIds", 0L),
			new Call("role", "roleIds", 21L, RoleType.REGULAR),
			new Call("role", "roleIds", 0L, RoleType.REGULAR),
			new Call("role", "siteRoleIds", 22L, RoleType.SITE),
			new Call("role", "siteRoleIds", 0L, RoleType.SITE),
			new Call("role", "orgRoleIds", 23L, RoleType.ORGANIZATION),
			new Call("role", "orgRoleIds", 0L, RoleType.ORGANIZATION),
			new Call("userGroup", "userGroupIds", 24L),
			new Call("userGroup", "userGroupIds", 0L),
			new Call("group", "groupIds", 25L),
			new Call("group", "groupIds", 0L));
	}

	private static UserBatchSpec _userSpec(long publicId, long privateId) {
		return new UserBatchSpec(
			null, EmailDomain.of("liferay.com"), "test", true, "",
			new long[] {20L, 0L}, new long[] {21L, 0L}, new long[] {24L, 0L},
			new long[] {22L, 0L}, new long[] {23L, 0L}, false, "en_US", true,
			publicId, privateId, new long[] {25L, 0L});
	}

	private record Call(
		String method, String parameter, long id, RoleType expected) {

		Call(String method, String parameter, long id) {
			this(method, parameter, id, null);
		}

	}

	private static class RecordingIds extends CompanyScopedIds {

		public RecordingIds(Call last) {
			_last = last;
		}

		@Override
		public long companyId(long userId) {
			_creatorUserIds.add(userId);

			return 10L;
		}

		@Override
		public void group(long companyId, String parameter, long id) {
			_record(companyId, "group", parameter, id);
		}

		@Override
		public void layoutSetPrototype(long companyId, String parameter, long id) {
			_record(companyId, "layoutSetPrototype", parameter, id);
		}

		@Override
		public void organization(long companyId, String parameter, long id) {
			_record(companyId, "organization", parameter, id);
		}

		@Override
		public void role(
			long companyId, String parameter, long id, RoleType expected) {

			_record(companyId, new Call("role", parameter, id, expected));
		}

		@Override
		public void userGroup(long companyId, String parameter, long id) {
			_record(companyId, "userGroup", parameter, id);
		}

		private void _record(
			long companyId, String method, String parameter, long id) {

			_record(companyId, new Call(method, parameter, id));
		}

		private void _record(long companyId, Call call) {
			assertEquals(10L, companyId);

			_calls.add(call);

			if (call.equals(_last)) {
				throw _marker;
			}
		}

		private final List<Call> _calls = new ArrayList<>();
		private final List<Long> _creatorUserIds = new ArrayList<>();
		private final Call _last;
		private final IllegalArgumentException _marker = new IllegalArgumentException(
			"ID checks complete");

	}

}
