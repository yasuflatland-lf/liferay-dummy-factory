package com.liferay.support.tools.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.liferay.portal.kernel.util.ProgressTracker;
import com.liferay.portal.kernel.util.ProgressTrackerThreadLocal;
import com.liferay.support.tools.constants.LDFPortletKeys;

import jakarta.portlet.PortletRequest;
import jakarta.portlet.PortletSession;

import java.lang.reflect.Proxy;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class ProgressManagerTest {

	@ParameterizedTest
	@NullAndEmptySource
	void absentIdUsesCommonTracker(String id) {
		assertEquals(
			LDFPortletKeys.COMMON_PROGRESS_ID,
			ProgressManager.resolveProgressId(id));
	}

	@Test
	void validIdsArePreserved() {
		for (String id : new String[] {"a", "Run_9-Z", "x".repeat(64)}) {
			assertEquals(id, ProgressManager.resolveProgressId(id));
		}
	}

	@Test
	void rejectsIdLongerThan64Characters() {
		_assertInvalid("x".repeat(65));
	}

	@ParameterizedTest
	@ValueSource(strings = {" ", "run A", "run.A", "run/A", "runA\n"})
	void rejectsIllegalCharactersWithoutRewriting(String id) {
		_assertInvalid(id);
	}

	@Test
	void finishingOneRunLeavesTheOtherApplicationTrackerIntact() {
		Map<String, Object> attributes = new HashMap<>();
		PortletRequest request = _request(attributes);
		ProgressManager first = new ProgressManager();
		ProgressManager second = new ProgressManager();
		ProgressTracker previous =
			ProgressTrackerThreadLocal.getProgressTracker();

		try {
			first.start(request, "run-A");

			ProgressTracker trackerA = assertInstanceOf(
				ProgressTracker.class,
				attributes.get(ProgressTracker.PERCENT + "run-A"));

			second.start(request, "run_B");

			ProgressTracker trackerB = assertInstanceOf(
				ProgressTracker.class,
				attributes.get(ProgressTracker.PERCENT + "run_B"));

			first.trackProgress(1, 4);
			second.trackProgress(3, 4);

			assertEquals(25, trackerA.getPercent());
			assertEquals(75, trackerB.getPercent());

			first.finish();

			assertFalse(
				attributes.containsKey(ProgressTracker.PERCENT + "run-A"));
			assertSame(
				trackerB, attributes.get(ProgressTracker.PERCENT + "run_B"));
			assertEquals(75, trackerB.getPercent());
		}
		finally {
			ProgressTrackerThreadLocal.setProgressTracker(previous);
		}
	}

	private void _assertInvalid(String id) {
		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class,
			() -> ProgressManager.resolveProgressId(id));

		String message = exception.getMessage();

		assertTrue(message.contains("progressId"));
		assertTrue(message.contains("[A-Za-z0-9_-]{1,64}"));

		if (!id.isBlank()) {
			assertFalse(message.contains(id));
		}
	}

	private PortletRequest _request(Map<String, Object> attributes) {
		PortletSession session = PortletSession.class.cast(
			Proxy.newProxyInstance(
				PortletSession.class.getClassLoader(),
				new Class<?>[] {PortletSession.class},
				(proxy, method, args) -> {
					switch (method.getName()) {
						case "setAttribute":
							assertEquals(PortletSession.APPLICATION_SCOPE, args[2]);
							attributes.put((String)args[0], args[1]);

							return null;
						case "removeAttribute":
							assertEquals(PortletSession.APPLICATION_SCOPE, args[1]);
							attributes.remove(args[0]);

							return null;
						default:
							throw new AssertionError(method);
					}
				}));

		return PortletRequest.class.cast(
			Proxy.newProxyInstance(
				PortletRequest.class.getClassLoader(),
				new Class<?>[] {PortletRequest.class},
				(proxy, method, args) -> {
					if (method.getName().equals("getPortletSession")) {
						return session;
					}

					throw new AssertionError(method);
				}));
	}

}
