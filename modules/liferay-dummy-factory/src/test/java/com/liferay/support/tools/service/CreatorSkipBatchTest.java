package com.liferay.support.tools.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.liferay.portal.kernel.exception.DuplicateGroupException;
import com.liferay.portal.kernel.exception.DuplicateOrganizationException;
import com.liferay.portal.kernel.exception.DuplicateRoleException;
import com.liferay.portal.kernel.exception.GroupKeyException;
import com.liferay.portal.kernel.exception.LayoutFriendlyURLException;
import com.liferay.portal.kernel.exception.LayoutNameException;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.transaction.TransactionConfig;
import com.liferay.portal.kernel.transaction.TransactionInvokerUtil;
import com.liferay.portal.kernel.util.LocaleUtil;
import com.liferay.support.tools.utils.ProgressCallback;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.function.IntFunction;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

class CreatorSkipBatchTest {

	@BeforeEach
	void setUp() {
		new TransactionInvokerUtil().setTransactionInvoker(
			new DirectTransactionInvoker() {

				@Override
				public <T> T invoke(
						TransactionConfig config, Callable<T> callable)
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
	}

	@AfterEach
	void tearDown() {
		new TransactionInvokerUtil().setTransactionInvoker(null);
	}

	@ParameterizedTest
	@EnumSource
	void createsAllInDisplayOrder(Creator creator) throws Throwable {
		_assertResult(_run(creator), 3, 0, null);
		assertEquals(_allNames, _names);
	}

	@ParameterizedTest
	@MethodSource("_skipCases")
	void skipsSecondAndReportsEveryAttempt(Creator creator, PortalException skip)
		throws Throwable {

		_failure = call -> (call == 2) ? skip : null;

		BatchResult<?> result = _run(creator);

		assertEquals(_allNames, _names);
		assertEquals(List.of("1/3", "2/3", "3/3"), _progress);
		_assertResult(
			result, 2, 1,
			"Created 2 of 3 " + creator._label + "; 1 skipped (last: " +
				_message(skip) + ").");
	}

	@ParameterizedTest
	@EnumSource
	void reportsLastDuplicateWhenAllSkipped(Creator creator) throws Throwable {
		_failure = creator._duplicate;

		_assertResult(
			_run(creator), 0, 3,
			"Created 0 of 3 " + creator._label + "; 3 skipped (last: " +
				_message(_failure.apply(3)) + ").");
		assertEquals(_allNames, _names);
	}

	@ParameterizedTest
	@EnumSource
	void stopsOnUnexpectedFailure(Creator creator) throws Throwable {
		_failure = call -> (call == 2) ? new PortalException("boom") : null;

		_assertStopped(creator, _run(creator));
	}

	@Test
	void siteCreatorLinksEachNewGroupInsideItsTransaction() throws Throwable {
		_assertResult(_sites(11L, 0L, 12L, false), 3, 0, null);
		assertEquals(
			Collections.nCopies(3, List.of(11L, 12L, true, true)), _links);
		assertEquals(
			List.of(
				"begin", "addGroup", "link", "end",
				"begin", "addGroup", "link", "end",
				"begin", "addGroup", "link", "end"),
			_events);
	}

	@ParameterizedTest
	@CsvSource({
		"21, 0, 0, 21, 0, true, false",
		"21, 22, 0, 22, 0, true, false",
		"0, 0, 23, 0, 23, false, true",
		"0, 22, 23, 22, 23, true, true"
	})
	void siteCreatorResolvesTemplateLinks(
			long siteTemplateId, long publicId, long privateId,
			long expectedPublicId, long expectedPrivateId,
			boolean publicEnabled, boolean privateEnabled)
		throws Throwable {

		_assertResult(
			_sites(siteTemplateId, publicId, privateId, false), 3, 0, null);
		assertEquals(
			Collections.nCopies(
				3, List.of(
					expectedPublicId, expectedPrivateId, publicEnabled,
					privateEnabled)),
			_links);
	}

	@Test
	void siteCreatorStopsWhenSecondLinkFails() throws Throwable {
		_assertStopped(Creator.SiteCreator, _sites(11L, 0L, 12L, true));
		assertEquals(
			Collections.nCopies(2, List.of(11L, 12L, true, true)), _links);
		assertEquals(
			List.of(
				"begin", "addGroup", "link", "end",
				"begin", "addGroup", "link", "end"),
			_events);
	}

	private void _assertResult(
		BatchResult<?> result, int count, int skipped, String error) {

		assertEquals(count == 3, result.success());
		assertEquals(count, result.count());
		assertEquals(3, result.requested());
		assertEquals(skipped, result.skipped());
		assertEquals(count, result.items().size());

		for (int i = 0; i < count; i++) {
			assertSame(_returned.get(i), result.items().get(i));
		}

		assertEquals(error, result.error());
	}

	private void _assertStopped(Creator creator, BatchResult<?> result) {
		assertEquals(List.of("Foo 1", "Foo 2"), _names);
		_assertResult(
			result, 1, 0,
			"Created 1 of 3 " + creator._label + "; 'Foo 2' failed: boom");
	}

	private static void _inject(Object creator, String name, Object value)
		throws ReflectiveOperationException {

		Field field = creator.getClass().getDeclaredField(name);

		field.setAccessible(true);
		field.set(creator, value);
	}

	private static String _message(PortalException skip) {
		String message = skip.getMessage();

		return ((message == null) || message.isBlank()) ?
			skip.getClass().getName() : message;
	}

	private static void _proxy(
			Object creator, String name, InvocationHandler handler)
		throws ReflectiveOperationException {

		Class<?> type = creator.getClass().getDeclaredField(name).getType();

		_inject(
			creator, name,
			Proxy.newProxyInstance(
				type.getClassLoader(), new Class<?>[] {type}, handler));
	}

	private BatchResult<?> _run(Creator creator) throws Throwable {
		return switch (creator) {
			case RoleCreator -> {
				RoleCreator roles = new RoleCreator();

				_wire(roles, "_roleLocalService", "addRole", 4);

				yield roles.create(1L, _batch, RoleType.REGULAR, "", _callback);
			}
			case OrganizationCreator -> {
				OrganizationCreator orgs = new OrganizationCreator();

				_wire(orgs, "_organizationLocalService", "addOrganization", 2);

				yield orgs.create(1L, _batch, 0L, false, _callback);
			}
			case SiteCreator -> {
				BatchResult<?> result = _sites(0L, 0L, 0L, false);

				assertEquals(List.of(), _links);

				yield result;
			}
			case LayoutCreator -> {
				LayoutCreator layouts = new LayoutCreator();

				_inject(layouts, "_companyScopedIds", new LocalIds());
				_wire(layouts, "_layoutLocalService", "addLayout", 5);

				yield layouts.create(
					1L, _batch, 2L, "portlet", false, false, _callback);
			}
		};
	}

	private BatchResult<?> _sites(
			long siteTemplateId, long publicId, long privateId, boolean failSecond)
		throws Throwable {

		SiteCreator sites = new SiteCreator();

		_inject(sites, "_companyScopedIds", new LocalIds());
		_wire(sites, "_groupLocalService", "addGroup", 6);
		_proxy(
			sites, "_sites",
			(proxy, method, args) -> {
				assertEquals("updateLayoutSetPrototypesLinks", method.getName());
				assertSame(_returned.get(_returned.size() - 1), args[0]);
				_links.add(List.of(args[1], args[2], args[3], args[4]));
				_events.add("link");

				if (failSecond && (_names.size() == 2)) {
					throw new PortalException("boom");
				}

				return null;
			});

		return sites.create(
			1L, 2L, _batch, SiteMembershipType.OPEN, 0L, siteTemplateId,
			true, false, true, "", publicId, privateId, _callback);
	}

	private static Stream<Arguments> _skipCases() {
		return Stream.concat(
			Stream.of(Creator.values()).map(
				creator -> Arguments.of(creator, creator._duplicate.apply(2))),
			Stream.of(
				Arguments.of(Creator.SiteCreator, new GroupKeyException("key")),
				Arguments.of(
					Creator.LayoutCreator, new LayoutFriendlyURLException(1))));
	}

	private void _wire(Object creator, String field, String add, int nameIndex)
		throws ReflectiveOperationException {

		_proxy(
			creator, field,
			(proxy, method, args) -> {
				assertEquals(add, method.getName());
				_events.add(add);

				Object name = args[nameIndex];

				if (name instanceof Map<?, ?> names) {
					name = names.values().iterator().next();
				}

				_names.add((String)name);

				if (creator instanceof RoleCreator) {
					assertEquals(Map.of(LocaleUtil.getDefault(), name), args[5]);
				}

				PortalException failure = _failure.apply(_names.size());

				if (failure != null) {
					throw failure;
				}

				Object item = TestModelProxyUtil.proxy(
					method.getReturnType(), Map.of());

				_returned.add(item);

				return item;
			});
	}

	private enum Creator {

		RoleCreator("roles", i -> new DuplicateRoleException("role " + i)),
		OrganizationCreator(
			"organizations", i -> new DuplicateOrganizationException("org " + i)),
		SiteCreator("sites", i -> new DuplicateGroupException("site " + i)),
		LayoutCreator("pages", i -> new LayoutNameException("page " + i));

		Creator(String label, IntFunction<PortalException> duplicate) {
			_label = label;
			_duplicate = duplicate;
		}

		private final IntFunction<PortalException> _duplicate;
		private final String _label;

	}

	private static class LocalIds extends CompanyScopedIds {

		@Override
		public long companyId(long userId) {
			return 2L;
		}

		@Override
		public void group(long companyId, String parameter, long id) {
		}

		@Override
		public void layoutSetPrototype(long companyId, String parameter, long id) {
		}

	}

	private final List<String> _allNames = List.of("Foo 1", "Foo 2", "Foo 3");
	private final BatchSpec _batch = new BatchSpec(3, "Foo");
	private final List<String> _events = new ArrayList<>();
	private IntFunction<PortalException> _failure = call -> null;
	private final List<List<?>> _links = new ArrayList<>();
	private final List<String> _names = new ArrayList<>();
	private final List<String> _progress = new ArrayList<>();
	private final ProgressCallback _callback =
		(current, total) -> _progress.add(current + "/" + total);
	private final List<Object> _returned = new ArrayList<>();

}
