package com.liferay.support.tools.workflow.spi;

import java.util.List;
import java.util.Map;

/**
 * Standard step result contract shared by workflow adapters.
 */
public record WorkflowStepResult(
	boolean success,
	int requested,
	int count,
	int skipped,
	List<Map<String, Object>> items,
	String error,
	Map<String, Object> data) {

	public WorkflowStepResult(
		boolean success, int requested, int count, int skipped,
		List<Map<String, Object>> items, String error) {

		this(success, requested, count, skipped, items, error, Map.of());
	}

	public WorkflowStepResult {
		if (requested < 0) {
			throw new IllegalStateException("requested must be >= 0");
		}

		if (count < 0) {
			throw new IllegalStateException("count must be >= 0");
		}

		if (skipped < 0) {
			throw new IllegalStateException("skipped must be >= 0");
		}

		error = WorkflowStepResultUtil.normalizeError(error);
		items = WorkflowStepResultUtil.copyItems(items);
		data = WorkflowStepResultUtil.copyMap(data);
	}

}
