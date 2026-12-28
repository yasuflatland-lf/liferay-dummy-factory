package com.liferay.support.tools.portlet.actions;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.support.tools.workflow.adapter.TestJsonObjects;

import java.util.stream.Stream;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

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
	@CsvSource({
		", 7", "'', 7", "'  ', 7", "5, 5", "' 4 ', 4", "-1, -1"
	})
	void parseOptionalIntDefaultsOnlyMissingOrBlankValues(
		String value, int expected) {

		assertEquals(
			expected, ResourceCommandUtil.parseOptionalInt(_data(value), "key", 7));
	}

	@Test
	void parseOptionalIntAcceptsJsonNumber() {
		JSONObject data = TestJsonObjects.object().put("key", 4);

		assertEquals(4, ResourceCommandUtil.parseOptionalInt(data, "key", 7));
	}

	@ParameterizedTest
	@ValueSource(strings = {"abc", "1.5", "2147483648"})
	void parseOptionalIntRejectsInvalidValues(String value) {
		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class,
			() -> ResourceCommandUtil.parseOptionalInt(_data(value), "key", 7));

		assertEquals("key must be an integer", exception.getMessage());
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

	@Nested
	class ReadStringList {

		@Test
		void trimsArrayEntriesWithoutSplittingCommas() {
			JSONObject data = TestJsonObjects.object().put(
				"key", TestJsonObjects.array().put(" Q1,Q2.csv ").put(" c.pdf "));

			assertArrayEquals(
				new String[] {"Q1,Q2.csv", "c.pdf"},
				ResourceCommandUtil.readStringList(data, "key"));
		}

		@Test
		void acceptsEmptyArray() {
			JSONObject data = TestJsonObjects.object().put(
				"key", TestJsonObjects.array());

			assertArrayEquals(
				new String[0], ResourceCommandUtil.readStringList(data, "key"));
		}

		@Test
		void splitsScalarAndTrimsAndDropsBlankTokens() {
			assertArrayEquals(
				new String[] {"a", "b"},
				ResourceCommandUtil.readStringList(_data(" a , ,b ,, "), "key"));
		}

		@ParameterizedTest
		@NullAndEmptySource
		@ValueSource(strings = {"  "})
		void returnsEmptyArrayForMissingOrBlankValue(String value) {
			assertArrayEquals(
				new String[0],
				ResourceCommandUtil.readStringList(_data(value), "key"));
		}

		@ParameterizedTest
		@MethodSource("_invalidEntries")
		void rejectsInvalidEntry(Object entry) {
			JSONObject data = TestJsonObjects.object().put(
				"key", TestJsonObjects.array().put("valid").put(entry));

			IllegalArgumentException exception = assertThrows(
				IllegalArgumentException.class,
				() -> ResourceCommandUtil.readStringList(data, "key"));

			assertEquals(
				"key entries must be non-blank strings", exception.getMessage());
		}

		private static Stream<Object> _invalidEntries() {
			return Stream.of(
				null, 42, TestJsonObjects.array(), TestJsonObjects.object(), "",
				"  ");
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
