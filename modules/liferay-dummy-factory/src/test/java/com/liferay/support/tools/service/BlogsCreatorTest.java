package com.liferay.support.tools.service;

import static com.liferay.support.tools.service.CreatorTestSupport.AcceptingIds;
import static com.liferay.support.tools.service.CreatorTestSupport.inject;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.liferay.blogs.model.BlogsEntry;
import com.liferay.blogs.service.BlogsEntryLocalService;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.transaction.TransactionInvokerUtil;
import com.liferay.support.tools.utils.ProgressCallback;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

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

		inject(_creator, "_companyScopedIds", new AcceptingIds());

		Class<?> service = BlogsEntryLocalService.class;

		inject(
			_creator, "_blogsEntryLocalService",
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
			"Created 0 of 3 blog entries; 3 skipped " +
				"(last: 'Foo 3' PortalException: boom).",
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
			"Created 2 of 3 blog entries; 1 skipped " +
				"(last: 'Foo 2' PortalException: boom).",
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
			"Created 2 of 3 blog entries; 1 skipped " +
				"(last: 'Foo 2' IllegalStateException: boom).",
			result.error());
	}

	@Test
	void storesTrackbacksInEachEntryTransaction() throws Throwable {
		BatchResult<BlogsEntry> result = _createWithTrackbacks(true, _urls);

		assertTrue(result.success(), result.error());
		assertEquals(
			List.of(
				"begin", "addEntry", "updateBlogsEntry", "end",
				"begin", "addEntry", "updateBlogsEntry", "end"),
			_events);
		assertSame(_first, result.items().get(0));
		assertSame(_third, result.items().get(1));
	}

	@Test
	void ignoresUrlsWhenTrackbacksAreDisabled() throws Throwable {
		_assertNoUpdate(_createWithTrackbacks(false, _urls));
	}

	@Test
	void skipsUpdateWithoutUrls() throws Throwable {
		_assertNoUpdate(_createWithTrackbacks(true, new String[0]));
	}

	private void _assertNoUpdate(BatchResult<BlogsEntry> result) {
		assertTrue(result.success(), result.error());
		assertEquals(
			List.of("begin", "addEntry", "end", "begin", "addEntry", "end"),
			_events);
		assertTrue(_trackbacks.isEmpty());
	}

	private BatchResult<BlogsEntry> _createWithTrackbacks(
			boolean enabled, String[] urls)
		throws Throwable {

		CreatorTestSupport.recordTransactions(_events);

		List<BlogsEntry> added = new ArrayList<>();

		CreatorTestSupport.injectProxy(
			_creator, "_blogsEntryLocalService",
			(proxy, method, args) -> {
				_events.add(method.getName());

				if (method.getName().equals("addEntry")) {
					BlogsEntry entry = (BlogsEntry)Proxy.newProxyInstance(
						BlogsEntry.class.getClassLoader(),
						new Class<?>[] {BlogsEntry.class},
						(model, setter, values) -> {
							assertEquals("setTrackbacks", setter.getName());
							assertSame(added.get(_trackbacks.size()), model);
							_trackbacks.add((String)values[0]);

							return null;
						});

					added.add(entry);

					return entry;
				}

				assertEquals("updateBlogsEntry", method.getName());
				assertSame(added.get(added.size() - 1), args[0]);
				assertEquals(added.size(), _trackbacks.size());
				assertEquals(
					"https://a.example/tb,https://b.example/tb",
					_trackbacks.get(added.size() - 1));

				return (added.size() == 1) ? _first : _third;
			});

		return _creator.create(
			1L,
			new BlogsBatchSpec(
				new BatchSpec(2, "Foo"), 2L, "body", "", "", false, enabled,
				urls),
			ProgressCallback.NOOP);
	}

	private final BlogsCreator _creator = new BlogsCreator();
	private final List<String> _events = new ArrayList<>();
	private Exception _exception = new PortalException("boom");
	private boolean _failAll;
	private final BlogsEntry _first = TestModelProxyUtil.proxy(
		BlogsEntry.class, Map.of());
	private final BlogsBatchSpec _spec = new BlogsBatchSpec(
		new BatchSpec(3, "Foo"), 2L, "body", "", "", false, false, null);
	private final BlogsEntry _third = TestModelProxyUtil.proxy(
		BlogsEntry.class, Map.of());
	private final List<String> _titles = new ArrayList<>();
	private final List<String> _trackbacks = new ArrayList<>();
	private final String[] _urls = {
		"https://a.example/tb", "https://b.example/tb"
	};

}
