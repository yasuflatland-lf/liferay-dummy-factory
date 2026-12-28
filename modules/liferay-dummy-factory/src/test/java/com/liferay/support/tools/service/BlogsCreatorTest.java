package com.liferay.support.tools.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.liferay.blogs.model.BlogsEntry;
import com.liferay.blogs.service.BlogsEntryLocalService;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.transaction.TransactionInvokerUtil;
import com.liferay.support.tools.utils.ProgressCallback;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BlogsCreatorTest {

	@BeforeEach
	void setUp() throws ReflectiveOperationException {
		new TransactionInvokerUtil().setTransactionInvoker(
			new DirectTransactionInvoker());

		_inject("_companyScopedIds", new LocalIds());

		Class<?> service = BlogsEntryLocalService.class;

		_inject(
			"_blogsEntryLocalService",
			Proxy.newProxyInstance(
				service.getClassLoader(), new Class<?>[] {service},
				(proxy, method, args) -> {
					assertEquals("addEntry", method.getName());
					_titles.add((String)args[1]);

					if (_failAll || (_titles.size() == 2)) {
						throw _exception;
					}

					return (_titles.size() == 1) ? _first : _third;
				}));
	}

	@AfterEach
	void tearDown() {
		new TransactionInvokerUtil().setTransactionInvoker(null);
	}

	@Test
	void reportsCauseWhenAllEntriesFail() throws Throwable {
		_failAll = true;

		BatchResult<BlogsEntry> result = _creator.create(
			1L, _spec, ProgressCallback.NOOP);

		assertFalse(result.success());
		assertEquals(0, result.count());
		assertEquals(3, result.requested());
		assertEquals(3, result.skipped());
		assertTrue(result.items().isEmpty());
		assertEquals(3, _titles.size());
		assertEquals(
			"Created 0 of 3 blog entries; 3 skipped (last: boom).",
			result.error());
	}

	@Test
	void continuesAndReportsProgressWhenSecondEntryFails() throws Throwable {
		List<String> progress = new ArrayList<>();

		BatchResult<BlogsEntry> result = _creator.create(
			1L, _spec, (current, total) -> progress.add(current + "/" + total));

		assertFalse(result.success());
		assertEquals(2, result.count());
		assertEquals(3, result.requested());
		assertEquals(1, result.skipped());
		assertEquals(List.of(_first, _third), result.items());
		assertEquals(List.of("Foo 1", "Foo 2", "Foo 3"), _titles);
		assertEquals(List.of("1/3", "2/3", "3/3"), progress);
		assertEquals(
			"Created 2 of 3 blog entries; 1 skipped (last: boom).",
			result.error());
	}

	@Test
	void skipsSecondEntryOnRuntimeException() throws Throwable {
		_exception = new IllegalStateException("boom");

		BatchResult<BlogsEntry> result = _creator.create(
			1L, _spec, ProgressCallback.NOOP);

		assertFalse(result.success());
		assertEquals(2, result.count());
		assertEquals(3, result.requested());
		assertEquals(1, result.skipped());
		assertEquals(List.of(_first, _third), result.items());
		assertEquals(List.of("Foo 1", "Foo 2", "Foo 3"), _titles);
		assertEquals(
			"Created 2 of 3 blog entries; 1 skipped (last: boom).",
			result.error());
	}

	private void _inject(String name, Object value)
		throws ReflectiveOperationException {

		Field field = BlogsCreator.class.getDeclaredField(name);

		field.setAccessible(true);
		field.set(_creator, value);
	}

	private final BlogsCreator _creator = new BlogsCreator();
	private Exception _exception = new PortalException("boom");
	private boolean _failAll;
	private final BlogsEntry _first = TestModelProxyUtil.proxy(
		BlogsEntry.class, Map.of());
	private final BlogsBatchSpec _spec = new BlogsBatchSpec(
		new BatchSpec(3, "Foo"), 2L, "body", "", "", false, false, null);
	private final BlogsEntry _third = TestModelProxyUtil.proxy(
		BlogsEntry.class, Map.of());
	private final List<String> _titles = new ArrayList<>();

	private static class LocalIds extends CompanyScopedIds {

		@Override
		public long companyId(long userId) {
			return 10L;
		}

		@Override
		public void group(long companyId, String parameter, long id) {
		}

	}

}
