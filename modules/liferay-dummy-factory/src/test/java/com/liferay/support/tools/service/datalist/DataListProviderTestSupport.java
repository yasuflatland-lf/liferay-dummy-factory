package com.liferay.support.tools.service.datalist;

import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.json.JSONFactory;
import com.liferay.portal.kernel.json.JSONFactoryUtil;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.service.GroupLocalService;
import com.liferay.portal.kernel.util.LocaleThreadLocal;
import com.liferay.support.tools.service.CompanyScopedIds;
import com.liferay.support.tools.service.DataListProvider;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

import static org.junit.jupiter.api.Assertions.*;

abstract class DataListProviderTestSupport {

	@BeforeEach
	void setUpJsonAndLocale() {
		// ParamUtil initializes PropsUtil, which requires a Liferay home.
		for (String key : List.of(
				"default.liferay.home", "liferay.home", "ehcache.disk.store.dir")) {

			_properties.put(key, System.getProperty(key));
		}

		System.setProperty("liferay.home", System.getProperty("java.io.tmpdir"));

		_jsonFactory = JSONFactoryUtil.getJSONFactory();
		_locale = LocaleThreadLocal.getDefaultLocale();

		LocaleThreadLocal.setDefaultLocale(Locale.US);
		new JSONFactoryUtil().setJSONFactory(
			proxy(
				JSONFactory.class,
				(proxy, method, args) -> switch (method.getName()) {
					case "createJSONArray" -> _jsonArray();
					case "createJSONObject" -> _jsonObject();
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

	static void assertOption(
		JSONArray options, int index, String label, String value) {

		JSONObject option = options.getJSONObject(index);

		assertEquals(label, option.getString("label"));
		assertEquals(value, option.getString("value"));
	}

	static void assertForeignGroupRejected(DataListProvider provider)
		throws Exception {

		IllegalArgumentException error = assertThrows(
			IllegalArgumentException.class, () -> groupOptions(provider, 21));

		assertEquals(
			"groupId 21 does not belong to the caller's company",
			error.getMessage());
	}

	static JSONArray groupOptions(DataListProvider provider, long groupId)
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
			10L, provider.getSupportedTypes()[0],
			request(Map.of("groupId", String.valueOf(groupId))));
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

	private static JSONArray _jsonArray() {
		List<JSONObject> options = new ArrayList<>();

		return proxy(
			JSONArray.class,
			(proxy, method, args) -> {
				switch (method.getName()) {
					case "put":
						options.add((JSONObject)args[0]);

						return proxy;
					case "length":
						return options.size();
					case "getJSONObject":
						return options.get((int)args[0]);
					default:
						throw new AssertionError(method);
				}
			});
	}

	private static JSONObject _jsonObject() {
		Map<String, String> values = new HashMap<>();

		return proxy(
			JSONObject.class,
			(proxy, method, args) -> {
				switch (method.getName()) {
					case "put":
						values.put((String)args[0], (String)args[1]);

						return proxy;
					case "getString":
						return values.get(args[0]);
					default:
						throw new AssertionError(method);
				}
			});
	}

	private JSONFactory _jsonFactory;
	private Locale _locale;
	private final Map<String, String> _properties = new HashMap<>();

}
