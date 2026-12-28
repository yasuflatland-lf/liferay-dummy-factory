package com.liferay.support.tools.portlet.actions;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.support.tools.workflow.adapter.TestJsonObjects;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class ResourceCommandUtilTest {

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

	@Nested
	class ParseOptionalId {

		@Test
		void parsesOptionalIdAndRejectsOverflow() {
			JSONObject data = TestJsonObjects.object();

			assertEquals(0L, ResourceCommandUtil.parseOptionalId(data, "id"));

			data.put("id", "  ");

			assertEquals(0L, ResourceCommandUtil.parseOptionalId(data, "id"));

			data.put("id", "5");

			assertEquals(5L, ResourceCommandUtil.parseOptionalId(data, "id"));

			data.put("id", "9223372036854775808");

			IllegalArgumentException exception = assertThrows(
				IllegalArgumentException.class,
				() -> ResourceCommandUtil.parseOptionalId(data, "id"));

			assertEquals("id must be a long", exception.getMessage());
		}

	}

}
