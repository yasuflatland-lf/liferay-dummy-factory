package com.liferay.support.tools.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class WebContentModeTest {

	@ParameterizedTest
	@CsvSource({"0, SIMPLE", "1, DUMMY", "2, STRUCTURE_TEMPLATE"})
	void mapsCodesBothWays(int code, WebContentMode mode) {
		assertEquals(mode, WebContentMode.fromCode(code));
		assertEquals(code, mode.code());
	}

	@ParameterizedTest
	@ValueSource(ints = {-1, 3})
	void rejectsUnknownCode(int code) {
		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class, () -> WebContentMode.fromCode(code));

		assertEquals("Unknown createContentsType: " + code, exception.getMessage());
	}

}
