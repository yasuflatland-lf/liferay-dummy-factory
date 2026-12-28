package com.liferay.support.tools.service.usecase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.LayoutSet;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.service.LayoutSetLocalService;
import com.liferay.support.tools.service.BatchResult;
import com.liferay.support.tools.service.BatchSpec;
import com.liferay.support.tools.service.EmailDomain;
import com.liferay.support.tools.service.UserBatchSpec;
import com.liferay.support.tools.service.UserCreator;
import com.liferay.support.tools.utils.ProgressCallback;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class UserCreateUseCaseTest {

	@Test
	void createPassesSpecToCreatorUnchanged() throws Throwable {
		UserBatchSpec spec = new UserBatchSpec(
			new BatchSpec(1, "testuser"), EmailDomain.of(null), "test", true, "",
			new long[] {11L}, new long[] {22L}, new long[0], new long[] {33L},
			new long[] {44L}, false, "en_US", false, 0L, 0L, new long[] {55L});
		User user = _user("testuser-1@liferay.com", "testuser-1", 101L);
		var creator = new UserCreator() {

			@Override
			public BatchResult<User> create(
				long creatorUserId, long companyId, UserBatchSpec actualSpec,
				ProgressCallback progress) {

				calls++;
				assertEquals(1L, creatorUserId);
				assertEquals(10L, companyId);
				assertSame(spec, actualSpec);
				assertSame(ProgressCallback.NOOP, progress);

				return BatchResult.success(1, List.of(user), 0);
			}

			int calls;

		};
		UserCreateUseCase useCase = new UserCreateUseCase(
			_neverCalledLayoutSetLocalService(), creator);

		useCase.create(1L, 10L, spec, ProgressCallback.NOOP);

		assertEquals(1, creator.calls);
	}

	@Test
	void createReturnsGroupIdZeroWhenGenerateLayoutsFalse() throws Throwable {
		User mockUser = _user("testuser-1@liferay.com", "testuser-1", 101L);

		UserCreateUseCase useCase = new UserCreateUseCase(
			_neverCalledLayoutSetLocalService(),
			_stubUserCreator(BatchResult.success(1, List.of(mockUser), 0)));

		BatchResult<UserItemResult> result = useCase.create(
			1L, 10L, _userBatchSpec(1, false), ProgressCallback.NOOP);

		assertTrue(result.success());
		UserItemResult item = result.items().get(0);
		assertEquals(0L, item.groupId());
		assertNull(item.publicLayoutSetPrototypeUuid());
		assertNull(item.privateLayoutSetPrototypeUuid());
	}

	@Test
	void createReturnsGroupIdZeroWhenPersonalSiteIsNull() throws Throwable {
		User mockUser = _user("testuser-1@liferay.com", "testuser-1", 101L);

		UserCreateUseCase useCase = new UserCreateUseCase(
			_neverCalledLayoutSetLocalService(),
			_stubUserCreator(BatchResult.success(1, List.of(mockUser), 0)));

		BatchResult<UserItemResult> result = useCase.create(
			1L, 10L, _userBatchSpec(1, true), ProgressCallback.NOOP);

		assertTrue(result.success());
		UserItemResult item = result.items().get(0);
		assertEquals(0L, item.groupId());
		assertNull(item.publicLayoutSetPrototypeUuid());
		assertNull(item.privateLayoutSetPrototypeUuid());
	}

	@Test
	void createPopulatesGroupIdAndUuidsWhenLayoutsGenerated() throws Throwable {
		Group mockGroup = TestModelProxyUtil.proxy(
			Group.class, Map.of("getGroupId", 201L));
		LayoutSet mockPublicLayoutSet = TestModelProxyUtil.proxy(
			LayoutSet.class,
			Map.of("getLayoutSetPrototypeUuid", "pub-uuid-1"));
		LayoutSet mockPrivateLayoutSet = TestModelProxyUtil.proxy(
			LayoutSet.class,
			Map.of("getLayoutSetPrototypeUuid", "priv-uuid-1"));

		User mockUser = _userWithGroup(
			"testuser-1@liferay.com", "testuser-1", 101L, mockGroup);

		UserCreateUseCase useCase = new UserCreateUseCase(
			_layoutSetLocalService(mockPublicLayoutSet, mockPrivateLayoutSet),
			_stubUserCreator(BatchResult.success(1, List.of(mockUser), 0)));

		BatchResult<UserItemResult> result = useCase.create(
			1L, 10L, _userBatchSpec(1, true), ProgressCallback.NOOP);

		assertTrue(result.success());
		UserItemResult item = result.items().get(0);
		assertEquals(201L, item.groupId());
		assertEquals("pub-uuid-1", item.publicLayoutSetPrototypeUuid());
		assertEquals("priv-uuid-1", item.privateLayoutSetPrototypeUuid());
	}

	@Test
	void createNormalizesEmptyStringUuidToNull() throws Throwable {
		Group mockGroup = TestModelProxyUtil.proxy(
			Group.class, Map.of("getGroupId", 201L));
		LayoutSet mockPublicLayoutSet = TestModelProxyUtil.proxy(
			LayoutSet.class, Map.of("getLayoutSetPrototypeUuid", ""));
		LayoutSet mockPrivateLayoutSet = TestModelProxyUtil.proxy(
			LayoutSet.class, Map.of("getLayoutSetPrototypeUuid", ""));

		User mockUser = _userWithGroup(
			"testuser-1@liferay.com", "testuser-1", 101L, mockGroup);

		UserCreateUseCase useCase = new UserCreateUseCase(
			_layoutSetLocalService(mockPublicLayoutSet, mockPrivateLayoutSet),
			_stubUserCreator(BatchResult.success(1, List.of(mockUser), 0)));

		BatchResult<UserItemResult> result = useCase.create(
			1L, 10L, _userBatchSpec(1, true), ProgressCallback.NOOP);

		assertTrue(result.success());
		UserItemResult item = result.items().get(0);
		assertEquals(201L, item.groupId());
		assertNull(item.publicLayoutSetPrototypeUuid());
		assertNull(item.privateLayoutSetPrototypeUuid());
	}

	@Test
	void createHandlesNullLayoutSetsGracefully() throws Throwable {
		Group mockGroup = TestModelProxyUtil.proxy(
			Group.class, Map.of("getGroupId", 201L));

		User mockUser = _userWithGroup(
			"testuser-1@liferay.com", "testuser-1", 101L, mockGroup);

		UserCreateUseCase useCase = new UserCreateUseCase(
			_layoutSetLocalService(null, null),
			_stubUserCreator(BatchResult.success(1, List.of(mockUser), 0)));

		BatchResult<UserItemResult> result = useCase.create(
			1L, 10L, _userBatchSpec(1, true), ProgressCallback.NOOP);

		assertTrue(result.success());
		UserItemResult item = result.items().get(0);
		assertEquals(201L, item.groupId());
		assertNull(item.publicLayoutSetPrototypeUuid());
		assertNull(item.privateLayoutSetPrototypeUuid());
	}

	@Test
	void createHandlesLayoutSetFetchException() throws Throwable {
		Group mockGroup = TestModelProxyUtil.proxy(
			Group.class, Map.of("getGroupId", 201L));

		User mockUser = _userWithGroup(
			"testuser-1@liferay.com", "testuser-1", 101L, mockGroup);

		LayoutSetLocalService throwingService =
			(LayoutSetLocalService)Proxy.newProxyInstance(
				LayoutSetLocalService.class.getClassLoader(),
				new Class<?>[] {LayoutSetLocalService.class},
				(proxy, method, args) -> {
					if ("fetchLayoutSet".equals(method.getName())) {
						throw new RuntimeException("DB connection error");
					}

					return null;
				});

		UserCreateUseCase useCase = new UserCreateUseCase(
			throwingService,
			_stubUserCreator(BatchResult.success(1, List.of(mockUser), 0)));

		BatchResult<UserItemResult> result = useCase.create(
			1L, 10L, _userBatchSpec(1, true), ProgressCallback.NOOP);

		assertTrue(result.success());
		UserItemResult item = result.items().get(0);
		assertEquals(201L, item.groupId());
		assertNull(item.publicLayoutSetPrototypeUuid());
		assertNull(item.privateLayoutSetPrototypeUuid());
	}

	@ParameterizedTest
	@CsvSource(
		delimiter = '|',
		value = {
			"2|1|Created 1 of 2 users; 1 skipped " +
				"(last: 'testuser-2' MustNotBeDuplicate: duplicate screen name).",
			"3|0|Created 1 of 3 users; 'testuser-2' failed: duplicate email"
		})
	void createPreservesSkippedAndStoppedResults(
			int requested, int skipped, String error)
		throws Throwable {

		User mockUser = _user("testuser-1@liferay.com", "testuser-1", 101L);

		UserCreateUseCase useCase = new UserCreateUseCase(
			_neverCalledLayoutSetLocalService(),
			_stubUserCreator(
				BatchResult.failure(requested, List.of(mockUser), skipped, error)));

		BatchResult<UserItemResult> result = useCase.create(
			1L, 10L, _userBatchSpec(requested, false), ProgressCallback.NOOP);

		assertFalse(result.success());
		assertEquals(requested, result.requested());
		assertEquals(1, result.count());
		assertEquals(skipped, result.skipped());
		assertEquals(error, result.error());
		assertEquals(1, result.items().size());
		assertEquals(101L, result.items().get(0).userId());
	}

	private static User _user(
		String emailAddress, String screenName, long userId) {

		return TestModelProxyUtil.proxy(
			User.class,
			Map.of(
				"getEmailAddress", emailAddress,
				"getScreenName", screenName,
				"getUserId", userId));
	}

	private static User _userWithGroup(
		String emailAddress, String screenName, long userId, Group group) {

		Map<String, Object> values = new java.util.HashMap<>();

		values.put("getEmailAddress", emailAddress);
		values.put("getGroup", group);
		values.put("getScreenName", screenName);
		values.put("getUserId", userId);

		return TestModelProxyUtil.proxy(User.class, values);
	}

	private static LayoutSetLocalService _neverCalledLayoutSetLocalService() {
		return (LayoutSetLocalService)Proxy.newProxyInstance(
			LayoutSetLocalService.class.getClassLoader(),
			new Class<?>[] {LayoutSetLocalService.class},
			(proxy, method, args) -> {
				if ("fetchLayoutSet".equals(method.getName())) {
					throw new AssertionError(
						"fetchLayoutSet must not be called");
				}

				return null;
			});
	}

	private static LayoutSetLocalService _layoutSetLocalService(
		LayoutSet publicLayoutSet, LayoutSet privateLayoutSet) {

		return (LayoutSetLocalService)Proxy.newProxyInstance(
			LayoutSetLocalService.class.getClassLoader(),
			new Class<?>[] {LayoutSetLocalService.class},
			(proxy, method, args) -> {
				if ("fetchLayoutSet".equals(method.getName())) {
					boolean isPrivate = (Boolean)args[1];

					return isPrivate ? privateLayoutSet : publicLayoutSet;
				}

				return null;
			});
	}

	private static UserBatchSpec _userBatchSpec(
		int count, boolean generateLayouts) {

		return new UserBatchSpec(
			new BatchSpec(count, "testuser"),
			EmailDomain.of(null),
			"test",
			true,
			"",
			new long[0],
			new long[0],
			new long[0],
			new long[0],
			new long[0],
			false,
			"en_US",
			generateLayouts,
			0L,
			0L,
			new long[0]);
	}

	private static UserCreator _stubUserCreator(
		BatchResult<User> result) {

		return new UserCreator() {

			@Override
			public BatchResult<User> create(
				long creatorUserId, long companyId, UserBatchSpec spec,
				ProgressCallback progress) {

				return result;
			}

		};
	}

}
