package com.liferay.support.tools.workflow;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class WorkflowStepResultTest {

	@ParameterizedTest
	@MethodSource("com.liferay.support.tools.service.BatchResultContractCases#all")
	void constructorEnforcesBatchContract(
		boolean success, int count, int requested, int skipped, String error,
		boolean accepted) {

		Executable construct = () -> new WorkflowStepResult(
			success, requested, count, skipped, error, List.of(), Map.of());

		if (accepted) {
			assertDoesNotThrow(construct);
		}
		else {
			assertThrows(IllegalArgumentException.class, construct);
		}
	}

	@Test
	void constructorAcceptsZeroRequested() {
		assertDoesNotThrow(
			() -> new WorkflowStepResult(
				true, 0, 0, 0, null, List.of(), Map.of()));
	}

	@Test
	void constructorRejectsFailureWithCompleteCount() {
		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class,
			() -> new WorkflowStepResult(
				false, 1, 1, 0, "error", List.of(), Map.of()));

		assertEquals(
			"failure requires count to differ from requested",
			exception.getMessage());
	}

	@Test
	void constructorAcceptsCountGreaterThanItemsSize() {
		List<Map<String, Object>> items = List.of(
			Map.of("groupId", 201L, "siteName", "Site", "created", 3, "failed", 0));
		WorkflowStepResult result = new WorkflowStepResult(
			true, 3, 3, 0, null, items, Map.of());

		assertEquals(3, result.count());
		assertEquals(1, result.items().size());
		assertEquals(
			Map.of(
				"success", true, "requested", 3, "count", 3, "skipped", 0,
				"items", items),
			result.asMap());
		assertFalse(result.asMap().containsKey("error"));
		assertEquals(
			List.of("success", "requested", "count", "skipped", "items"),
			List.copyOf(result.asMap().keySet()));
	}

	@Test
	void constructorAcceptsCountLessThanItemsSizeOnFailure() {
		List<Map<String, Object>> items = List.of(
			Map.of("groupId", 201L, "created", 0, "failed", 1, "error", "x"),
			Map.of("groupId", 202L, "created", 0, "failed", 1, "error", "x"));
		WorkflowStepResult result = new WorkflowStepResult(
			false, 2, 0, 2, "x", items, Map.of());

		assertEquals(0, result.count());
		assertEquals(2, result.items().size());
		assertEquals(
			Map.of(
				"success", false, "requested", 2, "count", 0, "skipped", 2,
				"items", items, "error", "x"),
			result.asMap());
	}

	@Test
	void constructorRejectsSuccessWithIncompleteCount() {
		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class,
			() -> new WorkflowStepResult(
				true, 3, 2, 1, null, List.of(Map.of()), Map.of()));

		assertEquals(
			"success requires count to equal requested", exception.getMessage());
	}

	@Test
	void constructorRejectsNegativeRequested() {
		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class,
			() -> new WorkflowStepResult(
				false, -1, 0, 0, "x", List.of(), Map.of()));

		assertEquals(
			"requested must be greater than or equal to 0", exception.getMessage());
	}

	@Test
	void constructorRejectsNegativeCount() {
		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class,
			() -> new WorkflowStepResult(
				false, 1, -1, 2, "x", List.of(), Map.of()));

		assertEquals(
			"count must be greater than or equal to 0", exception.getMessage());
	}

	@Test
	void constructorRejectsNegativeSkipped() {
		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class,
			() -> new WorkflowStepResult(
				false, 1, 2, -1, "x", List.of(), Map.of()));

		assertEquals(
			"skipped must be greater than or equal to 0", exception.getMessage());
	}

	@Test
	void constructorRejectsCountPlusSkippedExceedingRequested() {
		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class,
			() -> new WorkflowStepResult(
				false, 2, 1, 2, "broken", List.of(Map.of()), Map.of()));

		assertEquals(
			"count + skipped must be less than or equal to requested",
			exception.getMessage());
	}

	@Test
	void constructorRejectsSuccessWithError() {
		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class,
			() -> new WorkflowStepResult(
				true, 1, 1, 0, "broken", List.of(Map.of()), Map.of()));

		assertEquals(
			"error must be null when success is true", exception.getMessage());
	}

	@Test
	void constructorRejectsFailureWithoutError() {
		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class,
			() -> new WorkflowStepResult(
				false, 1, 0, 1, null, List.of(), Map.of()));

		assertEquals(
			"error is required when success is false", exception.getMessage());
	}

	@Test
	void constructorPreservesNullItemValue() {
		Map<String, Object> item = new LinkedHashMap<>();

		item.put("title", null);

		WorkflowStepResult result = new WorkflowStepResult(
			true, 1, 1, 0, null, List.of(item), Map.of());

		assertTrue(result.items().get(0).containsKey("title"));
		assertNull(result.items().get(0).get("title"));
	}

	@Test
	void constructorPreservesNullDataValue() {
		Map<String, Object> data = new LinkedHashMap<>();

		data.put("slug", null);

		WorkflowStepResult result = new WorkflowStepResult(
			true, 1, 1, 0, null, List.of(), data);

		assertTrue(result.data().containsKey("slug"));
		assertNull(result.data().get("slug"));
	}

	@Test
	void constructorPreservesItemAndDataOrder() {
		List<String> keys = List.of("z", "b", "f", "a", "d", "c");
		Map<String, Object> fields = new LinkedHashMap<>();

		keys.forEach(key -> fields.put(key, key));

		WorkflowStepResult result = new WorkflowStepResult(
			true, 1, 1, 0, null, List.of(fields), fields);

		assertEquals(keys, List.copyOf(result.items().get(0).keySet()));
		assertEquals(keys, List.copyOf(result.data().keySet()));
	}

	@Test
	void constructorCopiesItemAndDataIntoUnmodifiableMaps() {
		Map<String, Object> item = new LinkedHashMap<>();
		Map<String, Object> data = new LinkedHashMap<>();

		item.put("title", "original");
		data.put("slug", "demo");

		WorkflowStepResult result = new WorkflowStepResult(
			true, 1, 1, 0, null, List.of(item), data);

		item.clear();
		data.clear();

		Map<String, Object> copy = result.items().get(0);

		assertEquals(Map.of("title", "original"), copy);
		assertThrows(UnsupportedOperationException.class, copy::clear);
		assertEquals(Map.of("slug", "demo"), result.data());
		assertThrows(UnsupportedOperationException.class, result.data()::clear);
	}

	@Test
	void constructorConvertsNullDataToEmptyUnmodifiableMap() {
		WorkflowStepResult result = new WorkflowStepResult(
			true, 1, 1, 0, null, List.of(), null);

		assertTrue(result.data().isEmpty());
		assertThrows(
			UnsupportedOperationException.class,
			() -> result.data().put("slug", "demo"));
	}

	@Test
	void asMapPreservesFieldOrderAndIsUnmodifiable() {
		WorkflowStepResult result = new WorkflowStepResult(
			false, 1, 0, 1, "error", List.of(), Map.of("slug", "demo"));
		Map<String, Object> values = result.asMap();

		assertEquals(
			List.of(
				"success", "requested", "count", "skipped", "items", "error",
				"data"),
			List.copyOf(values.keySet()));
		assertThrows(UnsupportedOperationException.class, values::clear);
	}

}
