package com.liferay.support.tools.portlet.actions;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.liferay.portal.kernel.util.Portal;
import com.liferay.support.tools.constants.LDFPortletKeys;

import jakarta.portlet.ResourceRequest;

import jakarta.servlet.http.HttpServletRequest;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;

import org.junit.jupiter.api.Test;

class ResourceCommandUtilTest {

	@Test
	void readsProgressIdFromOriginalRequestDespitePortletFiltering() {
		assertEquals("Run_1-A", _getProgressId("Run_1-A"));
	}

	@Test
	void absentProgressIdUsesDefault() {
		assertEquals(LDFPortletKeys.COMMON_PROGRESS_ID, _getProgressId(null));
	}

	@Test
	void invalidOriginalProgressIdIsRejected() {
		assertThrows(
			IllegalArgumentException.class, () -> _getProgressId("bad/id"));
	}

	@Test
	void validateCount_positive_passes() {
		assertDoesNotThrow(() -> ResourceCommandUtil.validateCount(1));
	}

	@Test
	void validateCount_zero_throws() {
		assertThrows(
			IllegalArgumentException.class,
			() -> ResourceCommandUtil.validateCount(0));
	}

	@Test
	void validateCount_negative_throws() {
		assertThrows(
			IllegalArgumentException.class,
			() -> ResourceCommandUtil.validateCount(-1));
	}

	@Test
	void validatePositiveId_positive_passes() {
		assertDoesNotThrow(
			() -> ResourceCommandUtil.validatePositiveId(1L, "id"));
	}

	@Test
	void validatePositiveId_zero_throws() {
		assertThrows(
			IllegalArgumentException.class,
			() -> ResourceCommandUtil.validatePositiveId(0L, "id"));
	}

	@Test
	void validatePositiveId_negative_throws() {
		assertThrows(
			IllegalArgumentException.class,
			() -> ResourceCommandUtil.validatePositiveId(-1L, "id"));
	}

	@Test
	void validateCountRejectsAboveMax() {
		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class,
			() -> ResourceCommandUtil.validateCount(1001));

		assertEquals(
			"count must be less than or equal to 1000", exception.getMessage());
	}

	@Test
	void validateCountAcceptsMax() {
		assertDoesNotThrow(() -> ResourceCommandUtil.validateCount(1000));
	}

	private String _getProgressId(String id) {
		ResourceRequest resourceRequest = _proxy(
			ResourceRequest.class, (proxy, method, args) -> null);
		HttpServletRequest wrapped = _proxy(
			HttpServletRequest.class, (proxy, method, args) -> null);
		HttpServletRequest original = _proxy(
			HttpServletRequest.class,
			(proxy, method, args) -> {
				if (method.getName().equals("getParameter") &&
					"progressId".equals(args[0])) {

					return id;
				}

				return null;
			});
		Portal portal = _proxy(
			Portal.class,
			(proxy, method, args) -> {
				switch (method.getName()) {
					case "getHttpServletRequest":
						assertSame(resourceRequest, args[0]);

						return wrapped;
					case "getOriginalServletRequest":
						assertSame(wrapped, args[0]);

						return original;
					default:
						throw new AssertionError(method);
				}
			});

		return ResourceCommandUtil.getProgressId(resourceRequest, portal);
	}

	private <T> T _proxy(Class<T> type, InvocationHandler handler) {
		return type.cast(
			Proxy.newProxyInstance(
				type.getClassLoader(), new Class<?>[] {type}, handler));
	}

}
