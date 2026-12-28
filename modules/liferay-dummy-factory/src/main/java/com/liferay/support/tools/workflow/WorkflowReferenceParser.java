package com.liferay.support.tools.workflow;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class WorkflowReferenceParser {

	private static final String _PROPERTY = "\\.[A-Za-z_][A-Za-z0-9_-]*";

	// /schema and openapi.json publish this text as the JSON Schema pattern.
	// Keep it valid ECMA-262 and use no Pattern flags.
	public static final Pattern REFERENCE_PATTERN = Pattern.compile(
		"^" + _reference("*") + "$");

	// The same grammar needs a possessive repeat because java.util.regex
	// otherwise recurses once per segment.
	private static final Pattern _REFERENCE_PREFIX_PATTERN = Pattern.compile(
		"(?!input[A-Za-z0-9_-])" + _reference("*+"));
	private static final Pattern _SEGMENT_PATTERN = Pattern.compile(
		"\\.([^.\\[]+)|\\[([0-9]+)\\]");

	public WorkflowReference parse(String expression) {
		if ((expression == null) || expression.isBlank()) {
			throw new IllegalArgumentException("reference expression is required");
		}

		Matcher prefix = _REFERENCE_PREFIX_PATTERN.matcher(expression);

		if (!prefix.lookingAt()) {
			throw new IllegalArgumentException(
				"reference must start with input or steps.<stepId>: " +
					expression);
		}

		if (prefix.end() < expression.length()) {
			throw new IllegalArgumentException(
				"invalid reference segment: " + expression.substring(prefix.end()));
		}

		Matcher matcher = _SEGMENT_PATTERN.matcher(expression);
		WorkflowReferenceTarget target = WorkflowReferenceTarget.INPUT;
		String stepId = null;

		if (expression.startsWith("steps.")) {
			target = WorkflowReferenceTarget.STEP_RESULT;
			matcher.find();
			stepId = matcher.group(1);
		}

		List<WorkflowReferenceSegment> segments = new ArrayList<>();

		while (matcher.find()) {
			if (matcher.group(1) != null) {
				segments.add(
					new WorkflowReferencePropertySegment(matcher.group(1)));
			}
			else {
				segments.add(
					new WorkflowReferenceIndexSegment(_index(matcher.group(2))));
			}
		}

		return new WorkflowReference(expression, target, stepId, segments);
	}

	private static int _index(String token) {
		try {
			return Integer.parseInt(token);
		}
		catch (NumberFormatException numberFormatException) {
			throw new IllegalArgumentException("reference index is too large");
		}
	}

	private static String _reference(String repeat) {
		String segments =
			"(" + _PROPERTY + "(" + _PROPERTY + "|\\[[0-9]+\\])" + repeat + ")?";

		return "(input" + segments + "|steps\\." +
			WorkflowStepDefinition.STEP_ID_GRAMMAR + segments + ")";
	}

}
