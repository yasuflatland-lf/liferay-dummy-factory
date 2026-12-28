package com.liferay.support.tools.service;

import java.util.stream.Stream;

import org.junit.jupiter.params.provider.Arguments;

public final class BatchResultContractCases {

	public static Stream<Arguments> accepted() {
		return all().filter(row -> (boolean)row.get()[5]);
	}

	/**
	 * Columns: success, count, requested, skipped, error, accepted.
	 */
	public static Stream<Arguments> all() {
		return Stream.of(
			Arguments.of(false, -1, 3, 0, "error", false),
			Arguments.of(false, 1, 3, -1, "error", false),
			Arguments.of(false, 0, 3, 0, "error", true),
			Arguments.of(false, 0, 3, 3, "error", true),
			Arguments.of(false, 1, 3, 2, "error", true),
			Arguments.of(false, 1, 3, 0, "error", true),
			Arguments.of(false, 1, 3, 3, "error", false),
			Arguments.of(true, 3, 3, 1, null, false),
			Arguments.of(false, 4, 3, 0, "error", false),
			Arguments.of(
				false, 1, Integer.MAX_VALUE, Integer.MAX_VALUE, "error", false),
			Arguments.of(true, 2, 3, 1, null, false),
			Arguments.of(false, 3, 3, 0, "error", false),
			Arguments.of(false, 0, 3, 0, null, false),
			Arguments.of(false, 0, 3, 0, "", false),
			Arguments.of(false, 0, 3, 3, null, false),
			Arguments.of(false, 0, 3, 3, "", false),
			Arguments.of(false, 0, 3, 3, "  ", false),
			Arguments.of(false, 1, 3, 0, null, false),
			Arguments.of(false, 1, 3, 0, "", false),
			Arguments.of(true, 3, 3, 0, "error", false),
			Arguments.of(true, 3, 3, 0, null, true),
			Arguments.of(true, 3, 3, 0, "  ", true));
	}

	private BatchResultContractCases() {
	}

}
