package com.liferay.support.tools.portlet.actions;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.support.tools.workflow.adapter.TestJsonObjects;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ResourceCommandUtilTest {

	@ParameterizedTest
	@CsvSource({
		", fallback", "'', fallback", "'  ', fallback",
		"'  value  ', '  value  '"
	})
	void optStringUsesDefaultOnlyForMissingOrBlankValues(
		String value, String expected) {

		assertEquals(
			expected,
			ResourceCommandUtil.optString(_data(value), "key", "fallback"));
	}

	@ParameterizedTest
	@CsvSource({
		", true, true", "'', true, true", "'  ', true, true",
		", false, false", "'false', true, false", "'true', false, true"
	})
	void optBooleanUsesDefaultOnlyForMissingOrBlankValues(
		String value, boolean defaultValue, boolean expected) {

		assertEquals(
			expected,
			ResourceCommandUtil.optBoolean(_data(value), "key", defaultValue));
	}

	@ParameterizedTest
	@CsvSource({"1, 1", "' 5 ', 5", "1000, 1000"})
	void parseCountAcceptsValidValues(String value, int expected) {
		assertEquals(
			expected,
			ResourceCommandUtil.parseCount(
				TestJsonObjects.object().put("count", value)));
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

	private JSONObject _data(String value) {
		JSONObject data = TestJsonObjects.object();

		if (value != null) {
			data.put("key", value);
		}

		return data;
	}

}
