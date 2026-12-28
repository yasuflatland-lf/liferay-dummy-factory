package com.liferay.support.tools.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.liferay.asset.kernel.model.AssetCategory;
import com.liferay.asset.kernel.model.AssetVocabulary;
import com.liferay.message.boards.model.MBCategory;
import com.liferay.message.boards.model.MBMessage;
import com.liferay.message.boards.model.MBThread;
import com.liferay.message.boards.service.MBThreadLocalService;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.service.UserLocalService;
import com.liferay.portal.kernel.transaction.Propagation;
import com.liferay.portal.kernel.transaction.TransactionConfig;
import com.liferay.portal.kernel.transaction.TransactionInvokerUtil;
import com.liferay.support.tools.utils.ProgressCallback;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CreatorPartialBatchTest {

	@BeforeEach
	void setUp() {
		new TransactionInvokerUtil().setTransactionInvoker(_invoker);
	}

	@AfterEach
	void tearDown() {
		new TransactionInvokerUtil().setTransactionInvoker(null);
	}

	@Test
	void vocabularyReturnsFirstEntity() throws Throwable {
		VocabularyCreator creator = new VocabularyCreator();

		_failSecondAdd(
			creator, "_assetVocabularyLocalService", "addVocabulary",
			AssetVocabulary.class);

		_assertPartial(
			"vocabularies", creator.create(1L, 2L, _batch, ProgressCallback.NOOP));
	}

	@Test
	void categoryReturnsFirstEntity() throws Throwable {
		CategoryCreator creator = new CategoryCreator();

		_failSecondAdd(
			creator, "_assetCategoryLocalService", "addCategory",
			AssetCategory.class);

		_assertPartial(
			"categories",
			creator.create(1L, 2L, 3L, _batch, ProgressCallback.NOOP));
	}

	@Test
	void messageBoardCategoryReturnsFirstEntity() throws Throwable {
		MBCategoryCreator creator = new MBCategoryCreator();

		_failSecondAdd(
			creator, "_mbCategoryLocalService", "addCategory", MBCategory.class);

		_assertPartial(
			"message board categories",
			creator.create(1L, 2L, _batch, "", ProgressCallback.NOOP));
	}

	@Test
	void threadReturnsFirstEntity() throws Throwable {
		MBThreadCreator creator = new MBThreadCreator();

		_wireMessages(creator);

		MBThreadBatchSpec spec = new MBThreadBatchSpec(
			_batch, 2L, 0L, "body", "html", AssetTagNames.EMPTY);

		_assertPartial(
			"message board threads",
			creator.create(1L, spec, ProgressCallback.NOOP));
	}

	@Test
	void replyPrefixesSubjectsButReportsUnprefixedFailure() throws Throwable {
		MBReplyCreator creator = new MBReplyCreator();

		_wireMessages(creator);

		MBThread thread = TestModelProxyUtil.proxy(
			MBThread.class,
			Map.of("getGroupId", 2L, "getCategoryId", 0L, "getRootMessageId", 4L));

		_inject(
			creator, "_mbThreadLocalService",
			TestModelProxyUtil.proxy(
				MBThreadLocalService.class, Map.of("getMBThread", thread)));

		MBReplyBatchSpec spec = new MBReplyBatchSpec(
			_batch, 3L, "body", "html", false, "en_US", AssetTagNames.EMPTY);

		_assertPartial(
			"message board replies",
			creator.create(1L, spec, ProgressCallback.NOOP));
		assertEquals("RE: Foo 1", _calls.get(0)[7]);
		assertEquals("RE: Foo 2", _calls.get(1)[7]);
	}

	private void _assertPartial(String label, BatchResult<?> result) {
		assertFalse(result.success());
		assertEquals(1, result.count());
		assertEquals(3, result.requested());
		assertEquals(0, result.skipped());
		assertEquals(1, result.items().size());
		assertSame(_first, result.items().get(0));
		assertEquals(
			"Created 1 of 3 " + label + "; 'Foo 2' failed: boom",
			result.error());
		assertEquals(2, _calls.size());
		assertEquals(2, _invoker._configs.size());
		assertEquals(List.of(1, 2), _addInvocations);

		for (TransactionConfig config : _invoker._configs) {
			assertEquals(Propagation.REQUIRED, config.getPropagation());
			assertArrayEquals(
				new Class<?>[] {Exception.class}, config.getRollbackForClasses());
		}
	}

	private void _failSecondAdd(
			Object creator, String fieldName, String addMethod, Class<?> model)
		throws ReflectiveOperationException {

		_inject(creator, "_companyScopedIds", new LocalIds());

		_first = TestModelProxyUtil.proxy(model, Map.of());

		Class<?> service = creator.getClass().getDeclaredField(fieldName).getType();

		_inject(
			creator, fieldName,
			Proxy.newProxyInstance(
				service.getClassLoader(), new Class<?>[] {service},
				(proxy, method, args) -> {
					assertEquals(addMethod, method.getName());
					_addInvocations.add(_invoker._activeInvocation);
					_calls.add(args);

					if (_calls.size() == 2) {
						throw new PortalException("boom");
					}

					return _first;
				}));
	}

	private static void _inject(Object creator, String name, Object value)
		throws ReflectiveOperationException {

		Field field = creator.getClass().getDeclaredField(name);

		field.setAccessible(true);
		field.set(creator, value);
	}

	private void _wireMessages(Object creator) throws ReflectiveOperationException {
		_failSecondAdd(
			creator, "_mbMessageLocalService", "addMessage", MBMessage.class);

		User user = TestModelProxyUtil.proxy(
			User.class, Map.of("getFullName", "Test User"));

		_inject(
			creator, "_userLocalService",
			TestModelProxyUtil.proxy(UserLocalService.class, Map.of("getUser", user)));
	}

	private final List<Integer> _addInvocations = new ArrayList<>();
	private final BatchSpec _batch = new BatchSpec(3, "Foo");
	private final List<Object[]> _calls = new ArrayList<>();
	private Object _first;
	private final RecordingTransactionInvoker _invoker =
		new RecordingTransactionInvoker();

	private static class RecordingTransactionInvoker extends DirectTransactionInvoker {

		@Override
		public <T> T invoke(TransactionConfig config, Callable<T> callable)
			throws Throwable {

			_configs.add(config);
			_activeInvocation = _configs.size();

			try {
				return super.invoke(config, callable);
			}
			finally {
				_activeInvocation = 0;
			}
		}

		private int _activeInvocation;
		private final List<TransactionConfig> _configs = new ArrayList<>();

	}

	private static class LocalIds extends CompanyScopedIds {

		@Override
		public long companyId(long userId) {
			return 10L;
		}

		@Override
		public void group(long companyId, String parameter, long id) {
		}

		@Override
		public void thread(long companyId, String parameter, long id) {
		}

		@Override
		public void vocabulary(long companyId, String parameter, long id) {
		}

	}

}
