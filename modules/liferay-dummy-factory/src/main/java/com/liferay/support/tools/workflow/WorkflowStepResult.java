package com.liferay.support.tools.workflow;

import com.liferay.support.tools.workflow.spi.WorkflowStepResultUtil;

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
			throw new IllegalStateException(
				"requested must be greater than or equal to 0");
		}

		if (count < 0) {
			throw new IllegalStateException(
				"count must be greater than or equal to 0");
		}

		if (skipped < 0) {
			throw new IllegalStateException(
				"skipped must be greater than or equal to 0");
		}

		error = WorkflowStepResultUtil.normalizeError(error);
		items = WorkflowStepResultUtil.copyItems(items);
		data = WorkflowStepResultUtil.copyMap(data);

		if (((long)count + skipped) > requested) {
			throw new IllegalStateException(
				"count + skipped must be less than or equal to requested");
		}

		if (success && (count != requested)) {
			throw new IllegalStateException(
				"success requires count to equal requested");
		}

		if (!success && (count == requested)) {
			throw new IllegalStateException(
				"failure requires count to differ from requested");
		}

		if (success && (error != null)) {
			throw new IllegalStateException(
				"error must be null when success is true");
		}

		if (!success && (error == null)) {
			throw new IllegalStateException(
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

}
