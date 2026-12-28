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
	void parseAcceptsValidExpressions(
		String expression, WorkflowReferenceTarget target, String stepId,
		List<WorkflowReferenceSegment> segments) {

		assertEquals(
			new WorkflowReference(expression, target, stepId, segments),
			new WorkflowReferenceParser().parse(expression));
	}

	@Test
	void parseHandlesLongReferencesWithoutStackOverflow() {
		WorkflowReferenceParser parser = new WorkflowReferenceParser();
		String properties = "input.a" + ".a".repeat(50000);
		String indexes = "input.a" + "[0]".repeat(50000);

		assertEquals(50001, parser.parse(properties).segments().size());
		assertEquals(50001, parser.parse(indexes).segments().size());

		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class, () -> parser.parse(indexes + "!"));

		assertEquals("invalid reference segment: !", exception.getMessage());
	}

	@ParameterizedTest
	@MethodSource("_rejectedExpressions")
	void parseRejectsInvalidExpressions(String expression, String expectedMessage) {
		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class,
			() -> new WorkflowReferenceParser().parse(expression));

		assertEquals(expectedMessage, exception.getMessage());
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

	private static Stream<Arguments> _acceptedExpressions() {
		WorkflowReferenceTarget input = WorkflowReferenceTarget.INPUT;
		WorkflowReferenceTarget step = WorkflowReferenceTarget.STEP_RESULT;
		WorkflowReferencePropertySegment items = _property("items");
		WorkflowReferenceIndexSegment zero = new WorkflowReferenceIndexSegment(0);
		WorkflowReferenceIndexSegment one = new WorkflowReferenceIndexSegment(1);

		return Stream.of(
			Arguments.of("input", input, null, List.of()),
			Arguments.of("input._name", input, null, List.of(_property("_name"))),
			Arguments.of("input.user-id", input, null, List.of(_property("user-id"))),
			Arguments.of("input.a1", input, null, List.of(_property("a1"))),
			Arguments.of("input.items[0]", input, null, List.of(items, zero)),
			Arguments.of("input.items[1]", input, null, List.of(items, one)),
			Arguments.of(
				"input.items[007]", input, null,
				List.of(items, new WorkflowReferenceIndexSegment(7))),
			Arguments.of(
				"input.items[2147483647]", input, null,
				List.of(items, new WorkflowReferenceIndexSegment(Integer.MAX_VALUE))),
			Arguments.of(
				"input.matrix[1][2]", input, null,
				List.of(_property("matrix"), one, new WorkflowReferenceIndexSegment(2))),
			Arguments.of(
				"input.a.b", input, null,
				List.of(_property("a"), _property("b"))),
			Arguments.of("steps.a", step, "a", List.of()),
			Arguments.of(
				"steps.a.items[0].id", step, "a",
				List.of(items, zero, _property("id"))),
			Arguments.of(
				"steps.1-a_b.x", step, "1-a_b",
				List.of(_property("x"))),
			Arguments.of(
				"steps.createSite.items[0].groupId", step, "createSite",
				List.of(items, zero, _property("groupId"))));
	}

	private static WorkflowReferencePropertySegment _property(String name) {
		return new WorkflowReferencePropertySegment(name);
	}

	private static Stream<Arguments> _rejectedExpressions() {
		String required = "reference expression is required";
		String root = "reference must start with input or steps.<stepId>: ";
		String segment = "invalid reference segment: ";

		return Stream.of(
			Arguments.of(null, required),
			Arguments.of("", required),
			Arguments.of(" ", required),
			Arguments.of("steps.].x", root + "steps.].x"),
			Arguments.of("steps.", root + "steps."),
			Arguments.of("result.step1", root + "result.step1"),
			Arguments.of("inputx", root + "inputx"),
			Arguments.of("inputs.a", root + "inputs.a"),
			Arguments.of("input-x.a", root + "input-x.a"),
			Arguments.of("input[0]", segment + "[0]"),
			Arguments.of("input.]", segment + ".]"),
			Arguments.of("input.", segment + "."),
			Arguments.of("input.1a", segment + ".1a"),
			Arguments.of("input.items[]", segment + "[]"),
			Arguments.of("input.items[-1]", segment + "[-1]"),
			Arguments.of("input.items[0]x", segment + "x"),
			Arguments.of("input\n", segment + "\n"),
			Arguments.of("input.page title", segment + " title"),
			Arguments.of("steps.a[0]", segment + "[0]"),
			Arguments.of("steps.a.items[abc]", segment + "[abc]"),
			Arguments.of("steps.a b.x", segment + " b.x"));
	}

	private static Stream<String> _sampleExpressions() {
		return Stream.concat(_acceptedExpressions(), _rejectedExpressions())
			.map(arguments -> (String)arguments.get()[0])
			.filter(expression -> expression != null);
	}

}
