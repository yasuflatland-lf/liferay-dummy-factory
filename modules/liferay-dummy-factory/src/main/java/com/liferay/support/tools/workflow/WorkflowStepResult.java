package com.liferay.support.tools.workflow;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record WorkflowStepResult(
	boolean success,
	int requested,
	int count,
	int skipped,
	String error,
	List<Map<String, Object>> items,
	Map<String, Object> data) {

	public WorkflowStepResult {
		if (requested < 0) {
			throw new IllegalArgumentException(
				"requested must be greater than or equal to 0");
		}

		if (count < 0) {
			throw new IllegalArgumentException(
				"count must be greater than or equal to 0");
		}

		if (skipped < 0) {
			throw new IllegalArgumentException(
				"skipped must be greater than or equal to 0");
		}

		error = _normalizeError(error);
		items = _copyItems(items);
		data = _copyMap(data);

		if (((long)count + skipped) > requested) {
			throw new IllegalArgumentException(
				"count + skipped must be less than or equal to requested");
		}

		if (success && (count != requested)) {
			throw new IllegalArgumentException(
				"success requires count to equal requested");
		}

		if (!success && (count == requested)) {
			throw new IllegalArgumentException(
				"failure requires count to differ from requested");
		}

		if (success && (error != null)) {
			throw new IllegalArgumentException(
				"error must be null when success is true");
		}

		if (!success && (error == null)) {
			throw new IllegalArgumentException(
				"error is required when success is false");
		}
	}

	public Map<String, Object> asMap() {
		Map<String, Object> values = new LinkedHashMap<>();

		values.put("success", success);
		values.put("requested", requested);
		values.put("count", count);
		values.put("skipped", skipped);
		values.put("items", items);

		if (error != null) {
			values.put("error", error);
		}

		if (!data.isEmpty()) {
			values.put("data", data);
		}

		return Collections.unmodifiableMap(values);
	}

	private static List<Map<String, Object>> _copyItems(
		List<Map<String, Object>> items) {

		List<Map<String, Object>> safeItems = new ArrayList<>();

		for (Map<String, Object> item : _nullSafeList(items)) {
			safeItems.add(_copyMap(item));
		}

		return List.copyOf(safeItems);
	}

	private static Map<String, Object> _copyMap(Map<String, Object> values) {
		if (values == null) {
			return Map.of();
		}

		return Collections.unmodifiableMap(new LinkedHashMap<>(values));
	}

	private static <T> List<T> _nullSafeList(List<T> values) {
		if (values == null) {
			return List.of();
		}

		return values;
	}

	private static String _normalizeError(String error) {
		if ((error == null) || error.isBlank()) {
			return null;
		}

		return error;
	}

}
