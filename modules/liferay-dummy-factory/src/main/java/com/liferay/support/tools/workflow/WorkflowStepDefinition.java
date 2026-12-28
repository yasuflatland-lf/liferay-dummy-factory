package com.liferay.support.tools.workflow;

import java.util.List;
import java.util.regex.Pattern;

public record WorkflowStepDefinition(
	String id,
	String operation,
	String idempotencyKey,
	List<WorkflowParameter> parameters,
	WorkflowErrorPolicy onErrorPolicy) {

	static final String STEP_ID_GRAMMAR = "[A-Za-z0-9_-]+";

	// /schema and openapi.json publish this pattern, so keep it valid
	// ECMA-262 and use no Pattern flags.
	public static final Pattern STEP_ID_PATTERN = Pattern.compile(
		"^" + STEP_ID_GRAMMAR + "$");

	public WorkflowStepDefinition {
		if ((id == null) || id.isBlank()) {
			throw new IllegalArgumentException("step id is required");
		}

		if (!STEP_ID_PATTERN.matcher(id).matches()) {
			throw new IllegalArgumentException(
				"step id must contain only letters, digits, hyphens, or underscores");
		}

		if ((operation == null) || operation.isBlank()) {
			throw new IllegalArgumentException("operation is required");
		}

		if ((idempotencyKey == null) || idempotencyKey.isBlank()) {
			throw new IllegalArgumentException("idempotencyKey is required");
		}

		if (parameters == null) {
			throw new IllegalArgumentException("parameters is required");
		}

		parameters = List.copyOf(parameters);

		if (onErrorPolicy == null) {
			throw new IllegalArgumentException("onErrorPolicy is required");
		}
	}

}
