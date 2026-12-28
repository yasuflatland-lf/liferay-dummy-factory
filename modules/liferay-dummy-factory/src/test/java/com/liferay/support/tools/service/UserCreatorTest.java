package com.liferay.support.tools.service;

import static com.liferay.support.tools.service.CreatorTestSupport.inject;
import static com.liferay.support.tools.service.CreatorTestSupport.injectProxy;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.liferay.portal.kernel.exception.UserEmailAddressException;
import com.liferay.portal.kernel.exception.UserScreenNameException;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.LayoutSetPrototype;
import com.liferay.portal.kernel.model.Organization;
import com.liferay.portal.kernel.model.Role;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.transaction.TransactionConfig;
import com.liferay.portal.kernel.transaction.TransactionInvokerUtil;
import com.liferay.support.tools.utils.CommonUtil;
import com.liferay.support.tools.utils.LifecycleTransactionInvoker;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.stream.Stream;

import net.datafaker.Faker;
import net.datafaker.providers.base.Name;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class UserCreatorTest {

	@BeforeEach
	void setUp() {
		new TransactionInvokerUtil().setTransactionInvoker(
			new DirectTransactionInvoker());
	}

	@AfterEach
	void tearDown() {
		new TransactionInvokerUtil().setTransactionInvoker(null);
	}

	@Test
	void nonFakerUsesLowercaseIdentifierForScreenNameAndEmail() throws Throwable {
		_create(2, "Foo", false);

		assertEquals(2, _calls.size());

		for (int i = 0; i < _calls.size(); i++) {
			Object[] args = _calls.get(i);
			String number = String.valueOf(i + 1);

			assertEquals("foo-" + number, args[6]);
			assertEquals("foo-" + number + "@example.com", args[7]);
			assertEquals("Foo", args[9]);
			assertEquals(number, args[11]);
		}
	}

	@Test
	void createsMembershipsRolesAndLayoutsInOneTransaction() throws Throwable {
		new TransactionInvokerUtil().setTransactionInvoker(
			new DirectTransactionInvoker() {

				@Override
				public <T> T invoke(TransactionConfig config, Callable<T> callable)
					throws Throwable {

					_events.add("begin");

					try {
						return super.invoke(config, callable);
					}
					finally {
						_events.add("end");
					}
				}

			});

		UserBatchSpec spec = new UserBatchSpec(
			new BatchSpec(1, "Foo"), EmailDomain.of("example.com"), "test",
			true, "", new long[] {11, 12}, null, null, new long[] {21},
			new long[] {22}, false, "en_US", true, 41L, 42L, new long[] {31, 32});

		BatchResult<User> result = _create(spec);

		assertTrue(result.success(), result.error());
		assertArrayEquals(new long[] {11, 12}, (long[])_calls.get(0)[21]);
		assertEquals(List.of(1L), _userIds(result));
		assertEquals(
			List.of(
				"begin", "addUserWithWorkflow foo-1",
				"addUserGroup [1, 31]", "addUserGroup [1, 32]",
				"addUserGroupRoles [1, 111, [21]]",
				"addUserGroupRoles [1, 31, [21]]",
				"addUserGroupRoles [1, 111, [22]]",
				"addUserGroupRoles [1, 112, [22]]",
				"init 1", "linkUserPersonalSite 1 41 42", "end"),
			_events);
	}

	@ParameterizedTest
	@MethodSource("_wrongRoleTypes")
	void rejectsWrongRoleTypeBeforeBatch(
		String parameter, RoleType expected, RoleType actual) {

		_roleTypes.put(23L, actual);

		long[] ids = {23};

		_assertRejected(
			_roleSpec(
				1, new long[] {11}, expected == RoleType.REGULAR ? ids : null,
				expected == RoleType.SITE ? ids : null,
				expected == RoleType.ORGANIZATION ? ids : null, null),
			parameter + " 23 is not a " +
				expected.name().toLowerCase(Locale.ROOT) + " role");
	}

	@ParameterizedTest
	@ValueSource(longs = {0, 12, 32})
	void rejectsSiteRolesWithoutSiteBeforeBatch(long target) {
		_assertRejected(
			_roleSpec(
				1, target == 12 ? new long[] {12} : null, null,
				new long[] {21}, null, target == 32 ? new long[] {32} : null),
			"siteRoleIds requires a site in groupIds or an organization " +
				"with a site in organizationIds");
	}

	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void rejectsOrganizationRolesWithoutOrganizationBeforeBatch(boolean site) {
		_assertRejected(
			_roleSpec(
				1, null, null, null, new long[] {22},
				site ? new long[] {31} : null),
			"orgRoleIds requires organizationIds");
	}

	@Test
	void assignsSiteRolesThroughOrganizationSite() throws Throwable {
		_assertRoleCall(
			_roleSpec(1, new long[] {11}, null, new long[] {21}, null, null),
			"addUserGroupRoles [1, 111, [21]]");
	}

	@Test
	void assignsSiteRolesThroughGroup() throws Throwable {
		_assertRoleCall(
			_roleSpec(1, null, null, new long[] {21}, null, new long[] {31}),
			"addUserGroupRoles [1, 31, [21]]");
	}

	@Test
	void assignsOrganizationRolesWithoutSite() throws Throwable {
		_assertRoleCall(
			_roleSpec(1, new long[] {12}, null, null, new long[] {22}, null),
			"addUserGroupRoles [1, 112, [22]]");
	}

	@Test
	void resolvesRoleTargetsOncePerBatch() throws Throwable {
		int single = _targetLookupsFor(1);

		assertTrue(single > 0);
		assertEquals(single, _targetLookupsFor(3));
	}

	@Test
	void stopsAfterSecondUserMembershipFails() throws Throwable {
		_failMembershipFor = 2L;

		BatchResult<User> result = _create(
			new UserBatchSpec(
				new BatchSpec(3, "Foo"), EmailDomain.of("example.com"), "test",
				true, "", null, null, null, null, null, false, "en_US", false,
				0L, 0L, new long[] {31}));

		assertFalse(result.success());
		assertEquals(1, result.count());
		assertEquals(3, result.requested());
		assertEquals(0, result.skipped());
		assertEquals(List.of(1L), _userIds(result));
		assertTrue(
			result.error().startsWith("Created 1 of 3 users; 'foo-2' failed: "));
		assertTrue(result.error().contains("membership failed"));
		assertEquals(2, _calls.size());
		assertEquals(List.of("1/3"), _progress);
	}

	@Test
	void stopsAfterDuplicateEmailAndKeepsCreatedUsers() throws Throwable {
		_failAt = 3;
		_failure = new UserEmailAddressException.MustNotBeDuplicate(
			10L, "foo-3@example.com");

		BatchResult<User> result = _create(3, "Foo", false);

		assertFalse(result.success());
		assertEquals(2, result.count());
		assertEquals(3, result.requested());
		assertEquals(0, result.skipped());
		assertEquals(List.of(1L, 2L), _userIds(result));
		assertTrue(
			result.error().startsWith("Created 2 of 3 users; 'foo-3' failed: "));
		assertTrue(result.error().contains(_failure.getMessage()));
		assertEquals(List.of("1/3", "2/3"), _progress);
	}

	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void skipsDuplicateScreenNameAndContinues(boolean faker) throws Throwable {
		_failAt = 2;
		_failure = new UserScreenNameException.MustNotBeDuplicate(
			101L, faker ? "ian.smith2" : "foo-2");

		BatchResult<User> result = _create(3, "Foo", faker);

		assertFalse(result.success());
		assertEquals(2, result.count());
		assertEquals(3, result.requested());
		assertEquals(1, result.skipped());
		assertEquals(List.of(1L, 3L), _userIds(result));
		assertEquals(
			"Created 2 of 3 users; 1 skipped (last: '" +
				(faker ? "Foo-2" : "foo-2") + "' MustNotBeDuplicate: " +
					_failure.getMessage() + ").",
			result.error());
		assertEquals(List.of("1/3", "2/3", "3/3"), _progress);
	}

	@ParameterizedTest
	@ValueSource(strings = {"My Users", ".a", "a..b"})
	void fakerIgnoresBaseNameForScreenName(String baseName) throws Throwable {
		BatchResult<User> result = _create(1, baseName, true);

		assertTrue(result.success(), result.error());
		assertEquals("ian.smith1", _calls.get(0)[6]);
	}

	@Test
	void fakerCommitFailureNamesGeneratedScreenName() throws Throwable {
		LifecycleTransactionInvoker invoker = new LifecycleTransactionInvoker(
			2, new IllegalStateException("commit failed"));

		invoker.failBeforeCommit = true;
		new TransactionInvokerUtil().setTransactionInvoker(invoker);

		BatchResult<User> result = _create(3, "Foo", true);

		assertFalse(result.success());
		assertEquals(1, result.count());
		assertEquals(3, result.requested());
		assertEquals(0, result.skipped());
		assertEquals(List.of(1L), _userIds(result));
		assertTrue(result.error().contains("commit failed"), result.error());
		assertTrue(result.error().contains("ian.smith2"), result.error());
	}

	@Test
	void fakerFailureBeforeFactoryOmitsPreviousScreenName() throws Throwable {
		new TransactionInvokerUtil().setTransactionInvoker(
			new DirectTransactionInvoker() {

				@Override
				public <T> T invoke(TransactionConfig config, Callable<T> callable)
					throws Throwable {

					if (++_invocations == 2) {
						throw new IllegalStateException("transaction failed");
					}

					return super.invoke(config, callable);
				}

				private int _invocations;

			});

		BatchResult<User> result = _create(3, "Foo", true);

		assertFalse(result.success());
		assertEquals(List.of(1L), _userIds(result));
		assertEquals(1, _calls.size());
		assertTrue(result.error().contains("transaction failed"), result.error());
		assertFalse(result.error().contains("ian.smith1"), result.error());
	}

	@Test
	void fakerFailureNamesGeneratedScreenNameAndCause() throws Throwable {
		_failAt = 2;
		_failure = new IllegalStateException("service unavailable");

		BatchResult<User> result = _create(3, "Foo", true);

		assertFalse(result.success());
		assertEquals(0, result.skipped());
		assertEquals(List.of(1L), _userIds(result));
		assertEquals(2, _calls.size());
		assertTrue(result.error().contains((String)_calls.get(1)[6]));
		assertTrue(result.error().contains(_failure.getMessage()));
	}

	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void lowercasesIndependentlyOfTurkishLocale(boolean faker) throws Throwable {
		Locale original = Locale.getDefault();

		try {
			Locale.setDefault(Locale.forLanguageTag("tr-TR"));

			assertTrue(_create(1, "ITUser", faker).success());

			String expected = faker ? "ian.smith1" : "ituser-1";

			assertEquals(expected, _calls.get(0)[6]);
			assertEquals(expected + "@example.com", _calls.get(0)[7]);
		}
		finally {
			Locale.setDefault(original);
		}
	}

	@ParameterizedTest
	@ValueSource(strings = {".a", "..", "a..b"})
	void rejectsInvalidEmailLocalPartBeforeAddingUsers(String baseName) {
		assertThrows(
			IllegalArgumentException.class, () -> _create(1, baseName, false));

		assertTrue(_calls.isEmpty());
	}

	@ParameterizedTest
	@ValueSource(strings = {"a.", "a.b"})
	void acceptsSingleDotBeforeSuffix(String baseName) throws Throwable {
		assertTrue(_create(1, baseName, false).success());
		assertEquals(baseName + "-1@example.com", _calls.get(0)[7]);
	}

	@Test
	void keepsAllUsersWhenListenerFailsAfterSecondCommit() throws Throwable {
		new TransactionInvokerUtil().setTransactionInvoker(
			new LifecycleTransactionInvoker(2, new Exception("listener failed")));

		BatchResult<User> result = _create(3, "Foo", false);

		assertTrue(result.success());
		assertEquals(3, result.count());
		assertEquals(List.of(1L, 2L, 3L), _userIds(result));
	}

	private void _assertRejected(UserBatchSpec spec, String message) {
		CreatorTestSupport.recordTransactions(_events);

		IllegalArgumentException error = assertThrows(
			IllegalArgumentException.class, () -> _create(spec));

		assertEquals(message, error.getMessage());
		assertTrue(_calls.isEmpty());
		assertEquals(List.of(), _events);
	}

	private void _assertRoleCall(UserBatchSpec spec, String expected)
		throws Throwable {

		BatchResult<User> result = _create(spec);

		assertTrue(result.success(), result.error());
		assertEquals(
			List.of(expected),
			_events.stream().filter(
				event -> event.startsWith("addUserGroupRoles")
			).toList());
	}

	private CompanyScopedIds _companyScopedIds() throws Exception {
		CompanyScopedIds ids = new CompanyScopedIds();

		injectProxy(
			ids, "_roleLocalService",
			(proxy, method, args) -> {
				assertEquals("fetchRole", method.getName());

				return TestModelProxyUtil.proxy(
					Role.class,
					Map.of(
						"getCompanyId", 10L, "getType",
						_roleTypes.get(args[0]).toLiferayConstant()));
			});
		injectProxy(
			ids, "_organizationLocalService",
			(proxy, method, args) -> TestModelProxyUtil.proxy(
				Organization.class, Map.of("getCompanyId", 10L)));
		injectProxy(
			ids, "_groupLocalService",
			(proxy, method, args) -> _group((long)args[0]));
		injectProxy(
			ids, "_layoutSetPrototypeLocalService",
			(proxy, method, args) -> TestModelProxyUtil.proxy(
				LayoutSetPrototype.class, Map.of("getCompanyId", 10L)));

		return ids;
	}

	private BatchResult<User> _create(
			int count, String baseName, boolean faker)
		throws Throwable {

		UserBatchSpec spec = new UserBatchSpec(
			new BatchSpec(count, baseName), EmailDomain.of("example.com"),
			"test", true, "", null, null, null, null, null, faker, "en_US",
			false, 0L, 0L, null);

		return _create(spec);
	}

	private BatchResult<User> _create(UserBatchSpec spec) throws Throwable {
		return _creator().create(
			30L, 10L, spec,
			(current, total) -> _progress.add(current + "/" + total));
	}

	private UserCreator _creator() throws Exception {
		UserCreator creator = new UserCreator();

		injectProxy(
			creator, "_userLocalService",
			(proxy, method, args) -> {
				assertEquals("addUserWithWorkflow", method.getName());
				_events.add("addUserWithWorkflow " + args[6]);
				_calls.add(args);

				if (_calls.size() == _failAt) {
					throw _failure;
				}

				return TestModelProxyUtil.proxy(
					User.class, Map.of("getUserId", (long)_calls.size()));
			});

		inject(
			creator, "_commonUtil",
			new CommonUtil() {

				@Override
				public Faker createFaker(String locale) {
					return new _NameFaker();
				}

			});

		inject(creator, "_companyScopedIds", _companyScopedIds());
		_membershipServices(creator);
		_layoutServices(creator);

		return creator;
	}

	private Group _group(long id) {
		return TestModelProxyUtil.proxy(
			Group.class,
			Map.of(
				"getCompanyId", 10L, "getGroupId", id, "isSite",
				(id == 111) || (id == 31)));
	}

	private void _layoutServices(UserCreator creator) throws Exception {
		inject(
			creator, "_userLayoutInitializer",
			new UserLayoutInitializer() {

				@Override
				public void init(User user) {
					_events.add("init " + user.getUserId());
				}

			});
		inject(
			creator, "_layoutSetPrototypeLinker",
			new LayoutSetPrototypeLinker() {

				@Override
				public void linkUserPersonalSite(
					User user, long publicId, long privateId) {

					_events.add(
						"linkUserPersonalSite " + user.getUserId() + " " +
							publicId + " " + privateId);
				}

			});
	}

	private void _membershipServices(UserCreator creator) throws Exception {
		injectProxy(
			creator, "_userGroupRoleLocalService",
			(proxy, method, args) -> {
				assertEquals("addUserGroupRoles", method.getName());
				_events.add(method.getName() + " " + Arrays.deepToString(args));

				return List.of();
			});
		injectProxy(
			creator, "_groupLocalService",
			(proxy, method, args) -> {
				if (method.getName().equals("getOrganizationGroup")) {
					assertEquals(10L, args[0]);
					_targetLookups++;

					return _group(100L + (long)args[1]);
				}

				if (method.getName().equals("getGroup")) {
					_targetLookups++;

					return _group((long)args[0]);
				}

				assertEquals("addUserGroup", method.getName());
				_events.add(method.getName() + " " + Arrays.toString(args));

				if (args[0].equals(_failMembershipFor)) {
					throw new IllegalStateException("membership failed");
				}

				return true;
			});
	}

	private UserBatchSpec _roleSpec(
		int count, long[] organizations, long[] roles, long[] siteRoles,
		long[] orgRoles, long[] groups) {

		return new UserBatchSpec(
			new BatchSpec(count, "Foo"), EmailDomain.of("example.com"), "test",
			true, "", organizations, roles, null, siteRoles, orgRoles, false,
			"en_US", false, 0L, 0L, groups);
	}

	private int _targetLookupsFor(int count) throws Throwable {
		_targetLookups = 0;

		BatchResult<User> result = _create(
			_roleSpec(
				count, new long[] {11}, null, new long[] {21}, new long[] {22},
				new long[] {31}));

		assertTrue(result.success(), result.error());
		assertEquals(count, result.count());

		return _targetLookups;
	}

	private List<Long> _userIds(BatchResult<User> result) {
		return result.items().stream().map(User::getUserId).toList();
	}

	private static Stream<Arguments> _wrongRoleTypes() {
		return Map.of(
			"roleIds", RoleType.REGULAR, "siteRoleIds", RoleType.SITE,
			"orgRoleIds", RoleType.ORGANIZATION
		).entrySet().stream().flatMap(
			entry -> Arrays.stream(RoleType.values()).filter(
				type -> type != entry.getValue()
			).map(type -> Arguments.of(entry.getKey(), entry.getValue(), type)));
	}

	private final List<Object[]> _calls = new ArrayList<>();
	private final List<String> _events = new ArrayList<>();
	private int _failAt;
	private long _failMembershipFor;
	private Exception _failure;
	private final List<String> _progress = new ArrayList<>();
	private final Map<Long, RoleType> _roleTypes = new HashMap<>(
		Map.of(21L, RoleType.SITE, 22L, RoleType.ORGANIZATION));
	private int _targetLookups;

	private static class _NameFaker extends Faker {

		@Override
		public Name name() {
			return new Name(this) {

				@Override
				public String firstName() {
					return "Ian";
				}

				@Override
				public String lastName() {
					return "Smith";
				}

			};
		}

	}

}
