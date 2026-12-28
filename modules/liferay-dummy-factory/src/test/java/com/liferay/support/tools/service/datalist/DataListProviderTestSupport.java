package com.liferay.support.tools.service.datalist;

import com.liferay.portal.kernel.dao.orm.Criterion;
import com.liferay.portal.kernel.dao.orm.DynamicQuery;
import com.liferay.portal.kernel.dao.orm.Order;
import com.liferay.portal.kernel.dao.orm.OrderFactory;
import com.liferay.portal.kernel.dao.orm.OrderFactoryUtil;
import com.liferay.portal.kernel.dao.orm.RestrictionsFactory;
import com.liferay.portal.kernel.dao.orm.RestrictionsFactoryUtil;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.json.JSONFactory;
import com.liferay.portal.kernel.json.JSONFactoryUtil;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.language.Language;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.service.GroupLocalService;
import com.liferay.portal.kernel.util.LocaleThreadLocal;
import com.liferay.support.tools.service.CompanyScopedIds;
import com.liferay.support.tools.service.DataListProvider;
import com.liferay.support.tools.workflow.adapter.TestJsonObjects;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

import jakarta.servlet.http.HttpServletRequest;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.function.Executable;

import static org.junit.jupiter.api.Assertions.*;

abstract class DataListProviderTestSupport {

	@BeforeEach
	void setUpJsonAndLocale() {
		// ParamUtil initializes PropsUtil, which reads the Liferay home and
		// overwrites these system properties.
		for (String key : List.of(
				"default.liferay.home", "liferay.home", "ehcache.disk.store.dir")) {

			_properties.put(key, System.getProperty(key));
		}

		// Preset liferay.home or the PropsUtil static initializer throws a
		// NullPointerException.
		System.setProperty("liferay.home", System.getProperty("java.io.tmpdir"));

		_jsonFactory = JSONFactoryUtil.getJSONFactory();
		_locale = LocaleThreadLocal.getDefaultLocale();

		LocaleThreadLocal.setDefaultLocale(Locale.US);
		new JSONFactoryUtil().setJSONFactory(
			proxy(
				JSONFactory.class,
				(proxy, method, args) -> switch (method.getName()) {
					case "createJSONArray" -> TestJsonObjects.array();
					case "createJSONObject" -> TestJsonObjects.object();
					default -> throw new AssertionError(method);
				}));
	}

	@AfterEach
	void restoreJsonAndLocale() {
		new JSONFactoryUtil().setJSONFactory(_jsonFactory);
		LocaleThreadLocal.setDefaultLocale(_locale);

		_properties.forEach(
			(key, value) -> {
				if (value == null) {
					System.clearProperty(key);
				}
				else {
					System.setProperty(key, value);
				}
			});
	}

	@BeforeEach
	void setUpQueryFactories() {
		_orderFactory = OrderFactoryUtil.getOrderFactory();
		_restrictionsFactory = RestrictionsFactoryUtil.getRestrictionsFactory();

		new OrderFactoryUtil().setOrderFactory(
			proxy(
				OrderFactory.class,
				(proxy, method, args) -> {
					queryCalls.add(method.getName() + " " + args[0]);

					return proxy(Order.class, UNEXPECTED);
				}));
		new RestrictionsFactoryUtil().setRestrictionsFactory(
			proxy(
				RestrictionsFactory.class,
				(proxy, method, args) -> {
					queryCalls.add(
						method.getName() + " " + args[0] + " " + args[1]);

					return proxy(Criterion.class, UNEXPECTED);
				}));
	}

	@AfterEach
	void restoreQueryFactories() {
		new OrderFactoryUtil().setOrderFactory(_orderFactory);
		new RestrictionsFactoryUtil().setRestrictionsFactory(
			_restrictionsFactory);
	}

	<T> T queryService(Class<T> type, Supplier<List<?>> results) {
		DynamicQuery dynamicQuery = proxy(
			DynamicQuery.class,
			(proxy, method, args) -> {
				queryCalls.add(method.getName());

				return (method.getReturnType() == void.class) ? null : proxy;
			});

		return proxy(
			type,
			(proxy, method, args) -> {
				assertEquals("dynamicQuery", method.getName());

				if (args == null) {
					queryCalls.add("dynamicQuery()");

					return dynamicQuery;
				}

				assertEquals(1, args.length);
				assertSame(dynamicQuery, args[0]);

				queryCalls.add("dynamicQuery");

				return results.get();
			});
	}

	static void assertOption(
		JSONArray options, int index, String label, String value) {

		JSONObject option = options.getJSONObject(index);

		assertEquals(label, option.getString("label"));
		assertEquals(value, option.getString("value"));
	}

	static void assertForeignGroupRejected(DataListProvider provider)
		throws Exception {

		assertForeignGroupRejected(() -> groupOptions(provider, 21));
	}

	static void assertForeignGroupRejected(Executable request) {
		IllegalArgumentException error = assertThrows(
			IllegalArgumentException.class, request);

		assertEquals(
			"groupId 21 does not belong to the caller's company",
			error.getMessage());
	}

	static JSONArray groupOptions(DataListProvider provider, long groupId)
		throws Exception {

		return _groupOptions(
			provider, groupId,
			request(Map.of("groupId", String.valueOf(groupId))));
	}

	static JSONArray localizedGroupOptions(
			DataListProvider provider, long groupId, String key, String label)
		throws Exception {

		HttpServletRequest request = request(
			Map.of("groupId", String.valueOf(groupId)));

		inject(
			provider, "_language",
			proxy(
				Language.class,
				(proxy, method, args) -> {
					assertEquals("get", method.getName());
					assertEquals(2, args.length);
					assertSame(request, args[0]);
					assertEquals(key, args[1]);

					return label;
				}));

		return _groupOptions(provider, groupId, request);
	}

	private static JSONArray _groupOptions(
			DataListProvider provider, long groupId, HttpServletRequest request)
		throws Exception {

		CompanyScopedIds ids = new CompanyScopedIds();

		inject(
			ids, "_groupLocalService",
			proxy(
				GroupLocalService.class,
				(proxy, method, args) -> {
					assertEquals("fetchGroup", method.getName());
					assertTrue(groupId > 0, "Unexpected group lookup");
					assertEquals(groupId, args[0]);

					return TestModelProxyUtil.proxy(
						Group.class,
						Map.of("getCompanyId", groupId == 20 ? 10L : 11L));
				}));
		inject(provider, "_companyScopedIds", ids);

		return provider.getOptions(
			10L, provider.getSupportedTypes()[0], request);
	}

	static void inject(Object target, String name, Object value)
		throws ReflectiveOperationException {

		Field field = target.getClass().getDeclaredField(name);

		field.setAccessible(true);
		field.set(target, value);
	}

	static <T> T proxy(Class<T> type, InvocationHandler handler) {
		return type.cast(
			Proxy.newProxyInstance(
				type.getClassLoader(), new Class<?>[] {type}, handler));
	}

	static HttpServletRequest request(Map<String, String> parameters) {
		return proxy(
			HttpServletRequest.class,
			(proxy, method, args) -> {
				assertEquals("getParameter", method.getName());

				return parameters.get(args[0]);
			});
	}

	static final InvocationHandler UNEXPECTED = (proxy, method, args) -> {
		throw new AssertionError("Unexpected service call " + method);
	};

	final List<String> queryCalls = new ArrayList<>();

	private JSONFactory _jsonFactory;
	private OrderFactory _orderFactory;
	private RestrictionsFactory _restrictionsFactory;
	private Locale _locale;
	private final Map<String, String> _properties = new HashMap<>();

}
