package com.liferay.support.tools.service;

import static com.liferay.support.tools.service.CreatorTestSupport.AcceptingIds;
import static com.liferay.support.tools.service.CreatorTestSupport.inject;
import static com.liferay.support.tools.service.CreatorTestSupport.injectProxy;
import static com.liferay.support.tools.service.CreatorTestSupport.recordTransactions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.liferay.message.boards.model.MBCategory;
import com.liferay.message.boards.model.MBMessage;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.transaction.TransactionInvokerUtil;
import com.liferay.support.tools.utils.ProgressCallback;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(ModelHintsExtension.class)
class MBThreadCreatorTest {

	@BeforeEach
	void setUp() throws Exception {
		recordTransactions(_events);

		inject(_creator, "_companyScopedIds", new AcceptingIds());
		injectProxy(
			_creator, "_userLocalService",
			(proxy, method, args) -> {
				assertEquals("getUser", method.getName());
				_userLookups++;

				return TestModelProxyUtil.proxy(
					User.class, Map.of("getFullName", "User"));
			});
		injectProxy(
			_creator, "_mbMessageLocalService",
			(proxy, method, args) -> {
				assertEquals("addMessage", method.getName());
				_events.add("add");
				_messages.add(args);

				return TestModelProxyUtil.proxy(MBMessage.class, Map.of());
			});
	}

	@AfterEach
	void tearDown() {
		new TransactionInvokerUtil().setTransactionInvoker(null);
	}

	@Test
	void rootSkipsCategoryLookup() throws Throwable {
		_wireCategory(20L);

		assertTrue(_create(1, "Base", 0L).success());
		assertEquals(List.of("begin", "add", "end"), _events);
		assertEquals(0L, _messages.get(0)[4]);
	}

	@Test
	void usesZeroPriorityForNewThreads() throws Throwable {
		assertTrue(_create(1, "Base", 0L).success());
		assertEquals(0.0, _messages.get(0)[12]);
	}

	@Test
	void acceptsCategoryInTargetGroup() throws Throwable {
		_wireCategory(20L);

		assertTrue(_create(1, "Base", 40L).success());
		assertEquals(List.of("scope", "get", "begin", "add", "end"), _events);
		assertEquals(40L, _messages.get(0)[4]);
	}

	@Test
	void rejectsCategoryInAnotherGroupBeforeBatch() throws Exception {
		_wireCategory(21L);

		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class, () -> _create(1, "Base", 40L));

		assertEquals(
			"categoryId 40 does not belong to groupId 20", exception.getMessage());
		assertEquals(List.of("scope", "get"), _events);
		assertTrue(_messages.isEmpty());
	}

	@Test
	void acceptsLongestSubjectAtLimit() throws Throwable {
		String base = "x".repeat(253);

		assertTrue(_create(9, base, 0L).success());
		assertEquals(9, _messages.size());
		assertEquals(base + " 9", _messages.get(8)[7]);
	}

	@Test
	void rejectsLongestSubjectOverLimitBeforeBatch() {
		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class,
			() -> _create(10, "x".repeat(253), 0L));

		assertEquals(
			"baseName is too long: the longest generated value has 256 " +
				"characters, the limit is 255",
			exception.getMessage());
		assertTrue(_events.isEmpty());
		assertTrue(_messages.isEmpty());
		assertEquals(0, _userLookups);
	}

	private BatchResult<MBMessage> _create(
			int count, String base, long categoryId)
		throws Throwable {

		MBThreadBatchSpec spec = new MBThreadBatchSpec(
			new BatchSpec(count, base), 20L, categoryId, "body", "html", null);

		return _creator.create(1L, spec, ProgressCallback.NOOP);
	}

	private void _wireCategory(long groupId) throws Exception {
		CompanyScopedIds ids = new CompanyScopedIds();

		inject(
			_creator, "_companyScopedIds",
			new AcceptingIds() {

				@Override
				public void mbCategory(
						long companyId, long groupId, String parameter, long id) {

					assertEquals(10L, companyId);
					assertEquals("categoryId", parameter);
					assertEquals(40L, id);
					_events.add("scope");

					ids.mbCategory(companyId, groupId, parameter, id);
				}

			});
		injectProxy(
			ids, "_mbCategoryLocalService",
			(proxy, method, args) -> {
				assertEquals("fetchMBCategory", method.getName());
				assertEquals(40L, args[0]);
				_events.add("get");

				return TestModelProxyUtil.proxy(
					MBCategory.class,
					Map.of("getCompanyId", 10L, "getGroupId", groupId));
			});
	}

	private final MBThreadCreator _creator = new MBThreadCreator();
	private final List<String> _events = new ArrayList<>();
	private final List<Object[]> _messages = new ArrayList<>();
	private int _userLookups;

}
