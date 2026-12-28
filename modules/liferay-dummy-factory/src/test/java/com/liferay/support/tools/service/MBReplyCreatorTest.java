package com.liferay.support.tools.service;

import static com.liferay.support.tools.service.CreatorTestSupport.AcceptingIds;
import static com.liferay.support.tools.service.CreatorTestSupport.inject;
import static com.liferay.support.tools.service.CreatorTestSupport.injectProxy;
import static com.liferay.support.tools.service.CreatorTestSupport.recordTransactions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.liferay.message.boards.constants.MBThreadConstants;
import com.liferay.message.boards.exception.NoSuchThreadException;
import com.liferay.message.boards.model.MBMessage;
import com.liferay.message.boards.model.MBThread;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.service.ServiceContext;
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
class MBReplyCreatorTest {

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
				_scopeGroupIds.add(
					((ServiceContext)args[14]).getScopeGroupId());

				if (_messages.size() == 1) {
					return _first;
				}

				return TestModelProxyUtil.proxy(MBMessage.class, Map.of());
			});
		injectProxy(
			_creator, "_mbThreadLocalService",
			(proxy, method, args) -> {
				assertEquals("getMBThread", method.getName());
				assertEquals(30L, args[0]);
				_events.add("get");
				_lookups++;

				if (_deleteSecond && (_lookups == 2)) {
					throw new NoSuchThreadException("deleted");
				}

				return TestModelProxyUtil.proxy(
					MBThread.class,
					Map.of(
						"getGroupId", 20L + _lookups,
						"getCategoryId", 40L + _lookups,
						"getRootMessageId", 50L + _lookups));
			});
	}

	@AfterEach
	void tearDown() {
		new TransactionInvokerUtil().setTransactionInvoker(null);
	}

	@Test
	void preservesThreadPriority() throws Throwable {
		assertTrue(_create(1, "Base").success());
		assertEquals(MBThreadConstants.PRIORITY_NOT_GIVEN, _messages.get(0)[12]);
	}

	@Test
	void stopsWhenThreadDisappears() throws Throwable {
		_deleteSecond = true;

		BatchResult<MBMessage> result = _create(3, "Base");

		assertFalse(result.success());
		assertEquals(3, result.requested());
		assertEquals(0, result.skipped());
		assertEquals(1, result.count());
		assertEquals(List.of(_first), result.items());
		assertEquals(1, _messages.size());
		assertEquals(
			List.of("begin", "get", "add", "end", "begin", "get", "end"),
			_events);
	}

	@Test
	void readsCurrentThreadDetailsInsideEachTransaction() throws Throwable {
		assertTrue(_create(2, "Base").success());
		assertEquals(
			List.of(
				"begin", "get", "add", "end", "begin", "get", "add", "end"),
			_events);
		assertEquals(List.of(21L, 22L), _scopeGroupIds);
		assertEquals(21L, _messages.get(0)[3]);
		assertEquals(41L, _messages.get(0)[4]);
		assertEquals(30L, _messages.get(0)[5]);
		assertEquals(51L, _messages.get(0)[6]);
		assertEquals(22L, _messages.get(1)[3]);
		assertEquals(42L, _messages.get(1)[4]);
		assertEquals(30L, _messages.get(1)[5]);
		assertEquals(52L, _messages.get(1)[6]);
	}

	@Test
	void acceptsLongestSubjectAtLimit() throws Throwable {
		String base = "x".repeat(249);

		assertTrue(_create(9, base).success());
		assertEquals(9, _messages.size());
		assertEquals("RE: " + base + " 9", _messages.get(8)[7]);
	}

	@Test
	void rejectsLongestSubjectOverLimitBeforeBatch() {
		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class,
			() -> _create(10, "x".repeat(249)));

		assertEquals(
			"baseName is too long: the longest generated value has 256 " +
				"characters, the limit is 255",
			exception.getMessage());
		assertTrue(_events.isEmpty());
		assertTrue(_messages.isEmpty());
		assertEquals(0, _userLookups);
	}

	private BatchResult<MBMessage> _create(int count, String base)
		throws Throwable {

		MBReplyBatchSpec spec = new MBReplyBatchSpec(
			new BatchSpec(count, base), 30L, "body", "html", false,
			"en_US", null);

		return _creator.create(1L, spec, ProgressCallback.NOOP);
	}

	private boolean _deleteSecond;
	private final MBMessage _first = TestModelProxyUtil.proxy(
		MBMessage.class, Map.of());
	private int _lookups;
	private final MBReplyCreator _creator = new MBReplyCreator();
	private final List<String> _events = new ArrayList<>();
	private final List<Object[]> _messages = new ArrayList<>();
	private final List<Long> _scopeGroupIds = new ArrayList<>();
	private int _userLookups;

}
