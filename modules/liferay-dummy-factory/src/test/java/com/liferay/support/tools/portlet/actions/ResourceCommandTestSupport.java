package com.liferay.support.tools.portlet.actions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.liferay.portal.kernel.json.JSONFactory;
import com.liferay.portal.kernel.json.JSONFactoryUtil;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.portlet.bridges.mvc.MVCResourceCommand;
import com.liferay.portal.kernel.security.permission.PermissionChecker;
import com.liferay.portal.kernel.theme.ThemeDisplay;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.portal.kernel.util.ProgressTracker;
import com.liferay.portal.kernel.util.ProgressTrackerThreadLocal;
import com.liferay.portal.kernel.util.WebKeys;
import com.liferay.support.tools.service.BatchResult;
import com.liferay.support.tools.workflow.adapter.TestJsonObjects;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

import jakarta.portlet.PortletSession;
import jakarta.portlet.ResourceRequest;
import jakarta.portlet.ResourceResponse;
import jakarta.servlet.http.HttpServletRequest;

import java.io.ByteArrayOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;

class ResourceCommandTestSupport {

	<T> BatchResult<T> capture(Runnable assertions) {
		// Run assertions outside the template's catch (Throwable) block.
		_assertions = assertions;

		return BatchResult.failure(1, List.of(), 0, "Test stub created no items");
	}

	void inject(Object command, String name, Object value)
		throws ReflectiveOperationException {

		Field field = command.getClass().getDeclaredField(name);

		field.setAccessible(true);
		field.set(command, value);
	}

	void serve(
			MVCResourceCommand command, String creatorField, Object creator,
			JSONObject data)
		throws Exception {

		String response = _serve(command, creatorField, creator, data);

		assertNotNull(
			_assertions,
			() -> command.getClass().getSimpleName() +
				" did not reach the Creator stub. Response: " + response);

		_assertions.run();
	}

	void assertRejected(
			MVCResourceCommand command, String creatorField, Object creator,
			JSONObject data, String error)
		throws Exception {

		String response = _serve(command, creatorField, creator, data);

		assertNull(_assertions, "Rejected request reached the Creator");
		assertEquals("{error=" + error + ", success=false}", response);
	}

	private String _serve(
			MVCResourceCommand command, String creatorField, Object creator,
			JSONObject data)
		throws Exception {

		_assertions = null;

		HttpServletRequest servletRequest = _proxy(
			HttpServletRequest.class,
			(proxy, method, args) -> switch (method.getName()) {
				case "getParameter" ->
					"data".equals(args[0]) ? data.toString() : null;
				default -> null;
			});

		Portal portal = _proxy(
			Portal.class,
			(proxy, method, args) -> switch (method.getName()) {
				case "getCompanyId", "getUserId" -> 1L;
				case "getHttpServletRequest", "getOriginalServletRequest" ->
					servletRequest;
				case "getSiteDefaultLocale" -> {
					assertEquals(20L, args[0]);

					yield Locale.JAPAN;
				}
				default -> throw new UnsupportedOperationException(
					method.getName());
			});

		inject(command, "_portal", portal);
		inject(command, creatorField, creator);

		PortletSession session = TestModelProxyUtil.proxy(
			PortletSession.class, Map.of());
		ThemeDisplay themeDisplay = new ThemeDisplay();

		themeDisplay.setPermissionChecker(
			TestModelProxyUtil.proxy(
				PermissionChecker.class, Map.of("isOmniadmin", true)));

		ResourceRequest request = _proxy(
			ResourceRequest.class,
			(proxy, method, args) -> switch (method.getName()) {
				case "getAttribute" ->
					WebKeys.THEME_DISPLAY.equals(args[0]) ? themeDisplay : null;
				case "getPortletSession" -> session;
				default -> null;
			});

		ByteArrayOutputStream output = new ByteArrayOutputStream();
		ResourceResponse response = TestModelProxyUtil.proxy(
			ResourceResponse.class, Map.of("getPortletOutputStream", output));

		JSONFactory factory = _proxy(
			JSONFactory.class,
			(proxy, method, args) -> switch (method.getName()) {
				case "createJSONArray" -> TestJsonObjects.array();
				case "createJSONObject" ->
					(args == null) ? TestJsonObjects.object() : data;
				default -> throw new UnsupportedOperationException(
					method.getName());
			});

		Field field = JSONFactoryUtil.class.getDeclaredField("_jsonFactory");

		field.setAccessible(true);

		Object previousFactory = field.get(null);
		ProgressTracker previousTracker =
			ProgressTrackerThreadLocal.getProgressTracker();

		Method serve = command.getClass().getDeclaredMethod(
			"doServeResource", ResourceRequest.class, ResourceResponse.class);

		try {
			field.set(null, factory);

			// Interrupt the sleep in ProgressManager.finish().
			Thread.currentThread().interrupt();
			serve.invoke(command, request, response);
		}
		finally {
			Thread.interrupted();
			field.set(null, previousFactory);
			ProgressTrackerThreadLocal.setProgressTracker(previousTracker);
		}

		return output.toString(StandardCharsets.UTF_8);
	}

	private static <T> T _proxy(Class<T> type, InvocationHandler handler) {
		return type.cast(
			Proxy.newProxyInstance(
				type.getClassLoader(), new Class<?>[] {type}, handler));
	}

	private Runnable _assertions;

}
