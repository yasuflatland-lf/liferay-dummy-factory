package com.liferay.support.tools.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class BatchResultTest {

	@ParameterizedTest
	@MethodSource("com.liferay.support.tools.service.BatchResultContractCases#all")
	void constructorEnforcesBatchContract(
		boolean success, int count, int requested, int skipped, String error,
		boolean accepted) {

		Executable construct = () -> new BatchResult<>(
			success, count, requested, skipped, List.of(), error);

		if (accepted) {
			assertDoesNotThrow(construct);
		}
		else {
			assertThrows(IllegalArgumentException.class, construct);
		}
	}

	@Test
	void successFactory_countEqualsItemsSize() {
		BatchResult<String> result = BatchResult.success(
			3, List.of("a", "b", "c"), 0);

		assertTrue(result.success());
		assertEquals(3, result.count());
		assertEquals(3, result.requested());
		assertEquals(0, result.skipped());
		assertNull(result.error());
	}

	@Test
	void successFactory_countNotEqualRequested_throws() {
		assertThrows(
			IllegalArgumentException.class,
			() -> BatchResult.success(5, List.of("a", "b", "c"), 0));
	}

	@Test
	void failureFactory_setsSuccessFalseAndError() {
		BatchResult<String> result = BatchResult.failure(
			3, List.of("a"), 0, "Only 1 of 3 created.");

		assertFalse(result.success());
		assertEquals(1, result.count());
		assertEquals(3, result.requested());
		assertEquals("Only 1 of 3 created.", result.error());
	}

	@Test
	void failureFactory_nullItemsProducesEmptyList() {
		BatchResult<String> result = BatchResult.failure(
			3, null, 0, "error message");

		assertFalse(result.success());
		assertTrue(result.items().isEmpty());
	}

	@Test
	void constructor_requestedZero_throws() {
		assertThrows(
			IllegalArgumentException.class,
			() -> new BatchResult<>(true, 0, 0, 0, List.of(), null));
	}

	@Test
	void constructor_requestedNegative_throws() {
		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class,
			() -> new BatchResult<>(false, 0, -1, 0, List.of(), "error"));

		assertEquals("requested must be > 0", exception.getMessage());
	}

	@Test
	void constructor_nullItems_becomesEmptyList() {
		BatchResult<String> result = new BatchResult<>(
			false, 0, 1, 0, null, "error");

		assertTrue(result.items().isEmpty());
	}

	@Test
	void recordEquality_works() {
		assertEquals(
			BatchResult.success(2, List.of("a", "b"), 0),
			BatchResult.success(2, List.of("a", "b"), 0));
	}

}
