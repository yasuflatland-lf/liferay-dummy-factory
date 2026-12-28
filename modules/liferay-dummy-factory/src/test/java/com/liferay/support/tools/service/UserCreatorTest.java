package com.liferay.support.tools.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.liferay.portal.kernel.exception.UserEmailAddressException;
import com.liferay.portal.kernel.exception.UserScreenNameException;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.Organization;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.transaction.TransactionConfig;
import com.liferay.portal.kernel.transaction.TransactionInvokerUtil;
import com.liferay.support.tools.utils.CommonUtil;
import com.liferay.support.tools.utils.LifecycleTransactionInvoker;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;

import net.datafaker.Faker;
import net.datafaker.providers.base.Name;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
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
				"addUserGroupRoles [1, 111, [21]]",
				"addUserGroupRoles [1, 111, [22]]",
				"addUserGroupRoles [1, 112, [22]]",
				"addUserGroup [1, 31]", "addUserGroup [1, 32]",
				"addUserGroupRoles [1, 31, [21]]", "init 1",
				"linkUserPersonalSite 1 41 42", "end"),
			_events);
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
			"Created 2 of 3 users; 1 skipped (last: " + _failure.getMessage() +
				").",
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

		_service(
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

		_set(
			creator, "_commonUtil",
			new CommonUtil() {

				@Override
				public Faker createFaker(String locale) {
					return new _NameFaker();
				}

			});

		_set(creator, "_companyScopedIds", new _LocalIds());
		_membershipServices(creator);
		_layoutServices(creator);

		return creator;
	}

	private void _layoutServices(UserCreator creator) throws Exception {
		_set(
			creator, "_userLayoutInitializer",
			new UserLayoutInitializer() {

				@Override
				public void init(User user) {
					_events.add("init " + user.getUserId());
				}

			});
		_set(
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
		_service(
			creator, "_organizationLocalService",
			(proxy, method, args) -> {
				assertEquals("getOrganization", method.getName());

				long id = (long)args[0];
				Group group = TestModelProxyUtil.proxy(
					Group.class, Map.of("isSite", id == 11L));

				return TestModelProxyUtil.proxy(
					Organization.class,
					Map.of("getGroup", group, "getGroupId", 100L + id));
			});
		_service(
			creator, "_userGroupRoleLocalService",
			(proxy, method, args) -> {
				assertEquals("addUserGroupRoles", method.getName());
				_events.add(method.getName() + " " + Arrays.deepToString(args));

				return List.of();
			});
		_service(
			creator, "_groupLocalService",
			(proxy, method, args) -> {
				if (method.getName().equals("fetchGroup")) {
					return TestModelProxyUtil.proxy(
						Group.class, Map.of("isSite", args[0].equals(31L)));
				}

				assertEquals("addUserGroup", method.getName());
				_events.add(method.getName() + " " + Arrays.toString(args));

				if (args[0].equals(_failMembershipFor)) {
					throw new IllegalStateException("membership failed");
				}

				return true;
			});
	}

	private void _service(
			UserCreator creator, String name, InvocationHandler handler)
		throws Exception {

		Class<?> type = UserCreator.class.getDeclaredField(name).getType();

		_set(
			creator, name,
			Proxy.newProxyInstance(
				type.getClassLoader(), new Class<?>[] {type}, handler));
	}

	private void _set(UserCreator creator, String name, Object value)
		throws Exception {

		Field field = UserCreator.class.getDeclaredField(name);

		field.setAccessible(true);
		field.set(creator, value);
	}

	private List<Long> _userIds(BatchResult<User> result) {
		return result.items().stream().map(User::getUserId).toList();
	}

	private final List<Object[]> _calls = new ArrayList<>();
	private final List<String> _events = new ArrayList<>();
	private int _failAt;
	private long _failMembershipFor;
	private Exception _failure;
	private final List<String> _progress = new ArrayList<>();

	private static class _LocalIds extends CompanyScopedIds {

		@Override
		public void group(long companyId, String parameter, long id) {
		}

		@Override
		public void layoutSetPrototype(long companyId, String parameter, long id) {
		}

		@Override
		public void organization(long companyId, String parameter, long id) {
		}

		@Override
		public void role(long companyId, String parameter, long id) {
		}

	}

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
