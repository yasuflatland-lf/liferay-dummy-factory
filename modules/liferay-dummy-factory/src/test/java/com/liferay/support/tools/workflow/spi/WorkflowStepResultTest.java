package com.liferay.support.tools.workflow.spi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class WorkflowStepResultTest {

	@ParameterizedTest
	@CsvSource({
		"-1, 0, 0, requested must be >= 0",
		"1, -1, 0, count must be >= 0",
		"1, 0, -1, skipped must be >= 0"
	})
	void constructorRejectsNegativeCounts(
		int requested, int count, int skipped, String message) {

		IllegalStateException exception = assertThrows(
			IllegalStateException.class,
			() -> new WorkflowStepResult(
				false, requested, count, skipped, List.of(), "failed"));

		assertEquals(message, exception.getMessage());
	}

	@Test
	void constructorConvertsNullItemToEmptyMap() {
		WorkflowStepResult result = new WorkflowStepResult(
			true, 1, 1, 0, Collections.singletonList(null), null);

		assertEquals(List.of(Map.of()), result.items());
	}

	@Test
	void constructorNormalizesNullCollectionsAndBlankError() {
		WorkflowStepResult result = new WorkflowStepResult(
			true, 0, 0, 0, null, "  ", null);

		assertEquals(List.of(), result.items());
		assertEquals(Map.of(), result.data());
		assertNull(result.error());
	}

	@Test
	void constructorCopiesItemsAndDataPreservingOrderAndNulls() {
		Map<String, Object> item = new LinkedHashMap<>();
		Map<String, Object> data = new LinkedHashMap<>();
		List<Map<String, Object>> items = new ArrayList<>();

		item.put("name", "Demo");
		item.put("description", null);
		items.add(item);
		data.put("slug", null);
		data.put("groupId", 201L);

		WorkflowStepResult result = new WorkflowStepResult(
			true, 1, 1, 0, items, null, data);

		items.clear();
		item.clear();
		data.clear();

		assertEquals(1, result.items().size());

		Map<String, Object> copiedItem = result.items().get(0);

		assertEquals(
			List.of("name", "description"), List.copyOf(copiedItem.keySet()));
		assertEquals("Demo", copiedItem.get("name"));
		assertNull(copiedItem.get("description"));
		assertEquals(
			List.of("slug", "groupId"), List.copyOf(result.data().keySet()));
		assertNull(result.data().get("slug"));
		assertEquals(201L, result.data().get("groupId"));
		assertThrows(UnsupportedOperationException.class, result.items()::clear);
		assertThrows(UnsupportedOperationException.class, copiedItem::clear);
		assertThrows(UnsupportedOperationException.class, result.data()::clear);
	}

}
