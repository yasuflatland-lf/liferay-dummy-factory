package com.liferay.support.tools.workflow;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class WorkflowReferenceParser {

	private static final String _PROPERTY = "\\.[A-Za-z_][A-Za-z0-9_-]*";

	private static final String _SEGMENTS =
		"(" + _PROPERTY + "(" + _PROPERTY + "|\\[[0-9]+\\])*)?";

	private static final String _REFERENCE_PREFIX =
		"^(input" + _SEGMENTS + "|steps\\.[A-Za-z0-9_-]+" + _SEGMENTS + ")";

	public static final Pattern REFERENCE_PATTERN = Pattern.compile(
		_REFERENCE_PREFIX + "$");

	private static final Pattern _REFERENCE_PREFIX_PATTERN = Pattern.compile(
		_REFERENCE_PREFIX);
	private static final Pattern _SEGMENT_PATTERN = Pattern.compile(
		"\\.([^.\\[]+)|\\[([0-9]+)\\]");

	public WorkflowReference parse(String expression) {
		if ((expression == null) || expression.isBlank()) {
			throw new IllegalArgumentException("reference expression is required");
		}

		if (!REFERENCE_PATTERN.matcher(expression).matches()) {
			Matcher prefix = _REFERENCE_PREFIX_PATTERN.matcher(expression);

			if (!prefix.lookingAt()) {
				throw new IllegalArgumentException(
					"reference must start with input or steps.<stepId>: " +
						expression);
			}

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

}
