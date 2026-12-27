package com.liferay.support.tools.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class NamingPolicyTest {

	@ParameterizedTest
	@CsvSource({
		"DISPLAY, 0, Site 1",
		"DISPLAY, 11, Site 12",
		"IDENTIFIER, 0, Site-1",
		"IDENTIFIER, 11, Site-12",
		"HOST_PREFIX, 0, 1-Site",
		"HOST_PREFIX, 11, 12-Site"
	})
	void formatsOneBasedNumber(NamingPolicy policy, int index, String expected) {
		assertEquals(expected, policy.resolve("Site", index));
	}

	@ParameterizedTest
	@EnumSource(NamingPolicy.class)
	void rejectsNegativeIndex(NamingPolicy policy) {
		assertThrows(
			IllegalArgumentException.class, () -> policy.resolve("Site", -1));
	}

	@ParameterizedTest
	@EnumSource(NamingPolicy.class)
	void distinctInputsProduceDistinctNames(NamingPolicy policy) {
		List<Input> inputs = List.of(
			new Input("a", 0), new Input("a", 1), new Input("a1", 0),
			new Input("a", 10), new Input("1a", 0), new Input("a 1", 0),
			new Input("a-1", 0), new Input("1-a", 0));
		Set<String> names = new HashSet<>();

		for (Input input : inputs) {
			String name = policy.resolve(input.baseName(), input.index());

			assertTrue(names.add(name), () -> input + " repeated " + name);
		}
	}

	private record Input(String baseName, int index) {
	}

}
