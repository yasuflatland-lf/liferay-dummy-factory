package com.liferay.support.tools.workflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class WorkflowReferenceParserTest {

	@ParameterizedTest
	@MethodSource("_acceptedExpressions")
	void parseAcceptsValidExpressions(String expression) {
		WorkflowReference reference = new WorkflowReferenceParser().parse(expression);

		assertEquals(expression, reference.expression());
	}

	@Test
	void parseReadsStepSegments() {
		WorkflowReference workflowReference = new WorkflowReferenceParser().parse(
			"steps.createSite.items[0].groupId");

		assertEquals(WorkflowReferenceTarget.STEP_RESULT, workflowReference.target());
		assertEquals("createSite", workflowReference.stepId());
		assertEquals(
			List.of(
				new WorkflowReferencePropertySegment("items"),
				new WorkflowReferenceIndexSegment(0),
				new WorkflowReferencePropertySegment("groupId")),
			workflowReference.segments());
	}

	@ParameterizedTest
	@MethodSource("_rejectedExpressions")
	void parseRejectsInvalidExpressions(String expression, String offendingPart) {
		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class,
			() -> new WorkflowReferenceParser().parse(expression));

		if (!expression.isBlank()) {
			assertTrue(
				exception.getMessage().contains(offendingPart), exception.getMessage());
		}
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"input.items[2147483648]", "input.items[999999999999999999999999999999999999]"
	})
	void parseRejectsOversizedIndexes(String expression) {
		assertTrue(WorkflowReferenceParser.REFERENCE_PATTERN.matcher(expression).matches());

		IllegalArgumentException exception = assertThrowsExactly(
			IllegalArgumentException.class,
			() -> new WorkflowReferenceParser().parse(expression));

		assertEquals("reference index is too large", exception.getMessage());
	}

	@ParameterizedTest
	@MethodSource("_sampleExpressions")
	void parseAgreesWithReferencePattern(String expression) {
		boolean matches = WorkflowReferenceParser.REFERENCE_PATTERN.matcher(
			expression
		).matches();

		if (matches) {
			assertEquals(expression, new WorkflowReferenceParser().parse(expression).expression());
		}
		else {
			assertThrows(
				IllegalArgumentException.class,
				() -> new WorkflowReferenceParser().parse(expression));
		}
	}

	private static Stream<String> _acceptedExpressions() {
		return Stream.of(
			"input", "input.items[0]", "input.items[2147483647]", "input.a.b",
			"steps.a", "steps.a.items[0].id", "steps.1-a_b.x");
	}

	private static Stream<Arguments> _rejectedExpressions() {
		return Stream.of(
			Arguments.of("", ""),
			Arguments.of(" ", ""),
			Arguments.of("steps.].x", "].x"),
			Arguments.of("input[0]", "[0]"),
			Arguments.of("input.]", "]"),
			Arguments.of("input.", "."),
			Arguments.of("input.1a", "1a"),
			Arguments.of("input.items[]", "[]"),
			Arguments.of("input.items[-1]", "[-1]"),
			Arguments.of("input.items[0]x", "x"),
			Arguments.of("input\n", "\n"),
			Arguments.of("steps.", "."),
			Arguments.of("steps.a[0]", "[0]"),
			Arguments.of("steps.createSite[0]", "[0]"),
			Arguments.of("steps.a.items[abc]", "[abc]"),
			Arguments.of("steps.step1.items[abc]", "[abc]"),
			Arguments.of("steps.a b.x", " b.x"),
			Arguments.of("result.step1", "result.step1"));
	}

	private static Stream<String> _sampleExpressions() {
		return Stream.concat(
			_acceptedExpressions(),
			_rejectedExpressions().map(arguments -> (String)arguments.get()[0]));
	}

}
