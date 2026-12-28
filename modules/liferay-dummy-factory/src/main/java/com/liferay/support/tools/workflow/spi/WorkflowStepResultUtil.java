package com.liferay.support.tools.workflow.spi;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class WorkflowStepResultUtil {

	public static List<Map<String, Object>> copyItems(
		List<Map<String, Object>> items) {

		if (items == null) {
			return List.of();
		}

		return items.stream(
		).map(
			WorkflowStepResultUtil::copyMap
		).toList();
	}

	public static Map<String, Object> copyMap(Map<String, Object> values) {
		if (values == null) {
			return Map.of();
		}

		return Collections.unmodifiableMap(new LinkedHashMap<>(values));
	}

	public static String normalizeError(String error) {
		if ((error == null) || error.isBlank()) {
			return null;
		}

		return error;
	}

	private WorkflowStepResultUtil() {
	}

}
