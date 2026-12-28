package com.liferay.support.tools.workflow;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import com.liferay.support.tools.service.RoleType;
import com.liferay.support.tools.workflow.WorkflowParameterValues.BatchInput;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class WorkflowParameterValuesTest {

	@ParameterizedTest
	@MethodSource("_optionalIntCases")
	void optionalInt(Object raw, Object expected) {
		WorkflowParameterValues values = _values("count", raw);

		_assertResult(expected, () -> values.optionalInt("count", -99));
	}

	@ParameterizedTest
	@MethodSource("_optionalBooleanCases")
	void optionalBoolean(Object raw, Object expected) {
		WorkflowParameterValues values = _values("flag", raw);

		for (boolean defaultValue : new boolean[] {false, true}) {
			_assertResult(
				(expected == null) ? defaultValue : expected,
				() -> values.optionalBoolean("flag", defaultValue));
		}
	}

	@ParameterizedTest
	@MethodSource("_optionalLongCases")
	void optionalLong(Object raw, Object expected) {
		WorkflowParameterValues values = _values("groupId", raw);

		_assertResult(expected, () -> values.optionalLong("groupId", -99L));
	}

	@ParameterizedTest
	@MethodSource("_optionalStringCases")
	void optionalString(Object raw, Object expected) {
		WorkflowParameterValues values = _values("title", raw);

		_assertResult(expected, () -> values.optionalString("title", "default"));
	}

	@ParameterizedTest
	@MethodSource("_requirePositiveLongCases")
	void requirePositiveLong(Object raw, Object expected) {
		WorkflowParameterValues values = _values("groupId", raw);

		_assertResult(expected, () -> values.requirePositiveLong("groupId"));
	}

	@ParameterizedTest
	@MethodSource("_optionalPositiveLongArrayCases")
	void optionalPositiveLongArray(Object raw, Object expected) {
		WorkflowParameterValues values = _values("groupIds", raw);

		_assertResult(expected, () -> values.optionalPositiveLongArray("groupIds"));
	}

	@ParameterizedTest
	@MethodSource("_requirePositiveLongArrayCases")
	void requirePositiveLongArray(Object raw, Object expected) {
		WorkflowParameterValues values = _values("groupIds", raw);

		_assertResult(expected, () -> values.requirePositiveLongArray("groupIds"));
	}

	@ParameterizedTest
	@MethodSource("_invalidPositiveLongArrayCases")
	void positiveLongArrayReadersRejectInvalidValues(
		Object raw, String message) {

		WorkflowParameterValues values = _values("groupIds", raw);

		assertAll(
			() -> _assertRejected(
				message, () -> values.optionalPositiveLongArray("groupIds")),
			() -> _assertRejected(
				message, () -> values.requirePositiveLongArray("groupIds")));
	}

	@ParameterizedTest
	@MethodSource("_optionalStringArrayCases")
	void optionalStringArray(Object raw, Object expected) {
		WorkflowParameterValues values = _values("locales", raw);

		_assertResult(expected, () -> values.optionalStringArray("locales"));
	}

	@ParameterizedTest
	@MethodSource("_getCases")
	void get(Object raw, Object expected) {
		WorkflowParameterValues values = _values("value", raw);

		_assertResult(expected, () -> values.get("value"));
	}

	@ParameterizedTest
	@MethodSource("_requireCountCases")
	void requireCount(Object raw, Object expected) {
		WorkflowParameterValues values = _values("count", raw);

		_assertResult(expected, values::requireCount);
	}

	@ParameterizedTest
	@MethodSource("_requireTextCases")
	void requireText(Object raw, Object expected) {
		WorkflowParameterValues values = _values("title", raw);

		_assertResult(expected, () -> values.requireText("title"));
	}

	@ParameterizedTest
	@MethodSource("_requireBatchInputCases")
	void requireBatchInput(
		Object rawCount, Object rawBaseName, Object expected) {

		Map<String, Object> parameters = new HashMap<>();

		parameters.put("count", rawCount);
		parameters.put("baseName", rawBaseName);

		WorkflowParameterValues values = new WorkflowParameterValues(parameters);

		_assertResult(expected, values::requireBatchInput);
	}

	@ParameterizedTest
	@MethodSource("_optionalEnumCases")
	void optionalEnum(Object raw, Object expected) {
		WorkflowParameterValues values = _values("roleType", raw);

		_assertResult(
			expected,
			() -> values.optionalEnum(
				"roleType", RoleType::fromString, RoleType.REGULAR));
	}

	@Test
	void requireCountRejectsMissingCount() {
		WorkflowParameterValues values = new WorkflowParameterValues(Map.of());

		_assertRejected("count must be greater than 0", values::requireCount);
	}

	@Test
	void requireBatchInputRejectsMissingCount() {
		_assertRejected(
			"count must be greater than 0",
			_values("baseName", "a")::requireBatchInput);
	}

	@Test
	void requireBatchInputRejectsMissingBaseName() {
		_assertRejected(
			"baseName is required", _values("count", 1)::requireBatchInput);
	}

	@Test
	void requirePositiveLongArrayRequiresNamedArrayInput() {
		WorkflowParameterValues values = _values("groupId", new long[] {1L, 2L});

		_assertRejected(
			"groupIds is required",
			() -> values.requirePositiveLongArray("groupIds"));
	}

	private static void _assertRejected(String message, Supplier<?> accessor) {
		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class, accessor::get);

		assertEquals(message, exception.getMessage());
	}

	private static void _assertResult(Object expected, Supplier<?> accessor) {
		if (expected instanceof _Rejection rejection) {
			_assertRejected(rejection.message(), accessor);
		}
		else if (expected instanceof long[] longs) {
			assertArrayEquals(longs, (long[])accessor.get());
		}
		else if (expected instanceof String[] strings) {
			assertArrayEquals(strings, (String[])accessor.get());
		}
		else {
			assertEquals(expected, accessor.get());
		}
	}

	private static Stream<Arguments> _optionalIntCases() {
		_Rejection integer = new _Rejection("count must be an integer");

		return Stream.of(
			arguments(true, integer),
			arguments("true", integer),
			arguments("TRUE", integer),
			arguments(" true ", integer),
			arguments("", -99),
			arguments("   ", -99),
			arguments(null, -99),
			arguments(1, 1),
			arguments(1.0, 1),
			arguments(1.1, integer),
			arguments(1e30, integer),
			arguments(2147483648L, integer),
			arguments("2147483648", integer),
			arguments(-2147483649L, integer),
			arguments("-2147483649", integer),
			arguments(_OVERFLOW, integer),
			arguments(_OVERFLOW.toString(), integer),
			arguments("12", 12),
			arguments(" 12 ", 12),
			arguments("1.0", integer),
			arguments("abc", integer),
			arguments(0x1p30f, 1 << 30),
			arguments(_FRACTIONAL_DECIMAL, integer),
			arguments(4294968296L, integer),
			arguments(1000.9, integer),
			arguments(5L, 5));
	}

	private static Stream<Arguments> _optionalBooleanCases() {
		_Rejection invalid = new _Rejection("flag must be a boolean");

		return Stream.of(
			arguments(true, true),
			arguments("true", true),
			arguments("TRUE", true),
			arguments(" true ", invalid),
			arguments("", null),
			arguments("   ", null),
			arguments(null, null),
			arguments(1, invalid),
			arguments(1.0, invalid),
			arguments(1.1, invalid),
			arguments(1e30, invalid),
			arguments("12", invalid),
			arguments("abc", invalid),
			arguments(false, false),
			arguments("false", false),
			arguments("FALSE", false),
			arguments(" false ", invalid),
			arguments("yes", invalid));
	}

	private static Stream<Arguments> _optionalLongCases() {
		_Rejection invalid = new _Rejection("groupId must be a long");
		_Rejection integer = new _Rejection("groupId must be an integer");

		return Stream.of(
			arguments(true, invalid),
			arguments("true", invalid),
			arguments("TRUE", invalid),
			arguments(" true ", invalid),
			arguments("", -99L),
			arguments("   ", -99L),
			arguments(null, -99L),
			arguments(1, 1L),
			arguments(1.0, 1L),
			arguments(1.1, integer),
			arguments(1e30, integer),
			arguments("12", 12L),
			arguments(" 12 ", 12L),
			arguments("1.0", invalid),
			arguments("9223372036854775808", invalid),
			arguments("abc", invalid),
			arguments(20123.9, integer),
			arguments(Double.NaN, integer),
			arguments(Double.POSITIVE_INFINITY, integer),
			arguments(0x1p60, 1L << 60),
			arguments(Math.nextDown(0x1p63), 9223372036854774784L),
			arguments(0x1p30f, 1L << 30),
			arguments(0x1p63, integer),
			arguments(-0x1p63, Long.MIN_VALUE),
			arguments(Long.MIN_VALUE, Long.MIN_VALUE),
			arguments(_OVERFLOW, integer),
			arguments(_UNDERFLOW, integer),
			arguments(_FRACTIONAL_DECIMAL, integer),
			arguments(_MAX_DECIMAL, Long.MAX_VALUE),
			arguments(Long.MAX_VALUE, Long.MAX_VALUE),
			arguments(0, 0L),
			arguments(-1, -1L));
	}

	private static Stream<Arguments> _optionalStringCases() {
		_Rejection invalid = new _Rejection("title must be a string");

		return Stream.of(
			arguments(true, invalid),
			arguments("true", "true"),
			arguments("TRUE", "TRUE"),
			arguments(" true ", " true "),
			arguments("", ""),
			arguments(null, "default"),
			arguments(1, invalid),
			arguments(1.0, invalid),
			arguments(1.1, invalid),
			arguments(1e30, invalid),
			arguments("12", "12"),
			arguments("abc", "abc"),
			arguments(123, invalid));
	}

	private static Stream<Arguments> _requirePositiveLongCases() {
		_Rejection invalid = new _Rejection("groupId must be a positive long");
		_Rejection positive = new _Rejection("groupId must be positive");
		_Rejection integer = new _Rejection("groupId must be an integer");

		return Stream.of(
			arguments(true, invalid),
			arguments("true", invalid),
			arguments("TRUE", invalid),
			arguments(" true ", invalid),
			arguments("", positive),
			arguments("   ", positive),
			arguments(null, positive),
			arguments(1, 1L),
			arguments(1.0, 1L),
			arguments(1.1, integer),
			arguments(1e30, integer),
			arguments("12", 12L),
			arguments(" 12 ", 12L),
			arguments("1.0", invalid),
			arguments("9223372036854775808", invalid),
			arguments("abc", invalid),
			arguments(20123.9, integer),
			arguments(Double.NaN, integer),
			arguments(Double.POSITIVE_INFINITY, integer),
			arguments(0x1p60, 1L << 60),
			arguments(Math.nextDown(0x1p63), 9223372036854774784L),
			arguments(0x1p30f, 1L << 30),
			arguments(0x1p63, integer),
			arguments(-0x1p63, positive),
			arguments(Long.MIN_VALUE, positive),
			arguments(_OVERFLOW, integer),
			arguments(_UNDERFLOW, integer),
			arguments(_FRACTIONAL_DECIMAL, integer),
			arguments(_MAX_DECIMAL, Long.MAX_VALUE),
			arguments(Long.MAX_VALUE, Long.MAX_VALUE),
			arguments(0, positive),
			arguments(-1, positive));
	}

	private static Stream<Arguments> _invalidPositiveLongArrayCases() {
		String invalid = "groupIds must be a positive long";
		String positive = "groupIds must be positive";
		String integer = "groupIds must be an integer";

		return Stream.of(
			arguments(Arrays.asList(1, null), positive),
			arguments(List.of(1, " "), positive),
			arguments(List.of(1, ""), positive),
			arguments(List.of(1, 0), positive),
			arguments(List.of(1, -1), positive),
			arguments(List.of(1, "0"), positive),
			arguments(List.of(1, "-1"), positive),
			arguments(List.of(1, "abc"), invalid),
			arguments(List.of(1, true), invalid),
			arguments(List.of("1, 2"), invalid),
			arguments(List.of("1,,2"), invalid),
			arguments(List.of(" , "), invalid),
			arguments(List.of(1, 20123.9), integer),
			arguments(List.of(1, _OVERFLOW), integer),
			arguments(new Object[] {1, null}, positive),
			arguments(new String[] {"1", " "}, positive),
			arguments(new String[] {"1, 2"}, invalid),
			arguments(0, positive),
			arguments("abc", invalid),
			arguments("1,abc", invalid),
			arguments("1,0", positive));
	}

	private static Stream<Arguments> _optionalPositiveLongArrayCases() {
		_Rejection invalid = new _Rejection("groupIds must be a positive long");
		_Rejection positive = new _Rejection("groupIds must be positive");
		_Rejection integer = new _Rejection("groupIds must be an integer");

		return Stream.of(
			arguments(true, invalid),
			arguments("true", invalid),
			arguments("TRUE", invalid),
			arguments(" true ", invalid),
			arguments("", new long[0]),
			arguments("   ", new long[0]),
			arguments(null, new long[0]),
			arguments(1, new long[] {1L}),
			arguments(1.0, new long[] {1L}),
			arguments(1.1, integer),
			arguments(1e30, integer),
			arguments("12", new long[] {12L}),
			arguments(" 12 ", new long[] {12L}),
			arguments("abc", invalid),
			arguments(20123.9, integer),
			arguments(Double.NaN, integer),
			arguments(Double.POSITIVE_INFINITY, integer),
			arguments(0x1p60, new long[] {1L << 60}),
			arguments(Math.nextDown(0x1p63), new long[] {9223372036854774784L}),
			arguments(0x1p30f, new long[] {1L << 30}),
			arguments(0x1p63, integer),
			arguments(-0x1p63, positive),
			arguments(Long.MIN_VALUE, positive),
			arguments(_OVERFLOW, integer),
			arguments(_UNDERFLOW, integer),
			arguments(_FRACTIONAL_DECIMAL, integer),
			arguments(_MAX_DECIMAL, new long[] {Long.MAX_VALUE}),
			arguments(Long.MAX_VALUE, new long[] {Long.MAX_VALUE}),
			arguments(0, positive),
			arguments(-1, positive),
			arguments(List.of(1, 20123.9), integer),
			arguments(List.of(1, _OVERFLOW), integer),
			arguments(Arrays.asList(1, null), positive),
			arguments(List.of(1, " "), positive),
			arguments(List.of(1, "abc"), invalid),
			arguments("1,2", new long[] {1L, 2L}),
			arguments("1, 2", new long[] {1L, 2L}),
			arguments("1,,2", new long[] {1L, 2L}),
			arguments(",", new long[0]),
			arguments(List.of("1, 2"), invalid),
			arguments(List.of("1,,2"), invalid),
			arguments(List.of(" , "), invalid),
			arguments(new long[] {1L, 2L}, new long[] {1L, 2L}),
			arguments(new long[0], new long[0]),
			arguments(List.of(), new long[0]),
			arguments(List.of(1, 0), positive));
	}

	private static Stream<Arguments> _requirePositiveLongArrayCases() {
		_Rejection invalid = new _Rejection("groupIds must be a positive long");
		_Rejection integer = new _Rejection("groupIds must be an integer");
		_Rejection positive = new _Rejection("groupIds must be positive");
		_Rejection required = new _Rejection("groupIds is required");

		return Stream.of(
			arguments(true, invalid),
			arguments("true", invalid),
			arguments("TRUE", invalid),
			arguments(" true ", invalid),
			arguments("", required),
			arguments("   ", required),
			arguments(null, required),
			arguments(1, new long[] {1L}),
			arguments(1.0, new long[] {1L}),
			arguments(1.1, integer),
			arguments(1e30, integer),
			arguments("12", new long[] {12L}),
			arguments(" 12 ", new long[] {12L}),
			arguments("abc", invalid),
			arguments(20123.9, integer),
			arguments(Double.NaN, integer),
			arguments(Double.POSITIVE_INFINITY, integer),
			arguments(0x1p60, new long[] {1L << 60}),
			arguments(Math.nextDown(0x1p63), new long[] {9223372036854774784L}),
			arguments(0x1p30f, new long[] {1L << 30}),
			arguments(0x1p63, integer),
			arguments(-0x1p63, positive),
			arguments(Long.MIN_VALUE, positive),
			arguments(_OVERFLOW, integer),
			arguments(_UNDERFLOW, integer),
			arguments(_FRACTIONAL_DECIMAL, integer),
			arguments(_MAX_DECIMAL, new long[] {Long.MAX_VALUE}),
			arguments(Long.MAX_VALUE, new long[] {Long.MAX_VALUE}),
			arguments(0, positive),
			arguments(-1, positive),
			arguments(List.of(1, 20123.9), integer),
			arguments(List.of(1, _OVERFLOW), integer),
			arguments(Arrays.asList(1, null), positive),
			arguments(List.of(1, " "), positive),
			arguments(List.of(1, "abc"), invalid),
			arguments("1,2", new long[] {1L, 2L}),
			arguments("1, 2", new long[] {1L, 2L}),
			arguments("1,,2", new long[] {1L, 2L}),
			arguments(",", required),
			arguments(List.of("1, 2"), invalid),
			arguments(List.of("1,,2"), invalid),
			arguments(List.of(" , "), invalid),
			arguments(new long[] {1L, 2L}, new long[] {1L, 2L}),
			arguments(new long[0], required),
			arguments(List.of(), required),
			arguments(List.of(1, 0), positive));
	}

	private static Stream<Arguments> _optionalStringArrayCases() {
		_Rejection invalid = new _Rejection("locales must be a string or string array");

		return Stream.of(
			arguments(true, invalid),
			arguments("true", new String[] {"true"}),
			arguments("TRUE", new String[] {"TRUE"}),
			arguments(" true ", new String[] {" true "}),
			arguments("", new String[0]),
			arguments(null, new String[0]),
			arguments(1, invalid),
			arguments(1.0, invalid),
			arguments(1.1, invalid),
			arguments(1e30, invalid),
			arguments("12", new String[] {"12"}),
			arguments("abc", new String[] {"abc"}),
			arguments(List.of("a", 1.1), invalid),
			arguments(List.of("a", _OVERFLOW), invalid),
			arguments(Arrays.asList("a", null), new String[] {"a"}),
			arguments(List.of("a", " "), new String[] {"a"}),
			arguments("a,b", new String[] {"a", "b"}),
			arguments("1, 2", new String[] {"1", "2"}),
			arguments("1,,2", new String[] {"1", "2"}),
			arguments(",", new String[0]),
			arguments(List.of("Q1,Q2.csv"), new String[] {"Q1,Q2.csv"}),
			arguments(List.of("1, 2"), new String[] {"1, 2"}),
			arguments(List.of("1,,2"), new String[] {"1,,2"}),
			arguments(List.of(" , "), new String[] {" , "}),
			arguments(
				new String[] {" a,b ", null, " ", " c "},
				new String[] {" a,b ", " c "}),
			arguments(new long[] {1L, 2L}, invalid),
			arguments(List.of(), new String[0]),
			arguments(List.of(0), invalid));
	}

	private static Stream<Arguments> _getCases() {
		return Stream.of(
			arguments(true, true),
			arguments("true", "true"),
			arguments("TRUE", "TRUE"),
			arguments(" true ", " true "),
			arguments("", ""),
			arguments(null, null),
			arguments(1, 1),
			arguments(1.0, 1.0),
			arguments(1.1, 1.1),
			arguments(1e30, 1e30),
			arguments("12", "12"),
			arguments("abc", "abc"));
	}

	private static Stream<Arguments> _requireCountCases() {
		_Rejection integer = new _Rejection("count must be an integer");
		_Rejection positive = new _Rejection("count must be greater than 0");
		_Rejection maximum = new _Rejection(
			"count must be less than or equal to 1000");

		return Stream.of(
			arguments(true, integer),
			arguments("true", integer),
			arguments("TRUE", integer),
			arguments(" true ", integer),
			arguments("", positive),
			arguments(null, positive),
			arguments(1, 1),
			arguments(1.0, 1),
			arguments(1.1, integer),
			arguments(1.5, integer),
			arguments(Double.NaN, integer),
			arguments(Double.POSITIVE_INFINITY, integer),
			arguments("1.5", integer),
			arguments("1e30", integer),
			arguments(1e30, maximum),
			arguments(-1e30, positive),
			arguments(2147483648L, maximum),
			arguments("2147483648", maximum),
			arguments(-2147483649L, positive),
			arguments("-2147483649", positive),
			arguments(_OVERFLOW, maximum),
			arguments(_OVERFLOW.toString(), maximum),
			arguments(_UNDERFLOW, positive),
			arguments(_UNDERFLOW.toString(), positive),
			arguments("12", 12),
			arguments("abc", integer),
			arguments("   ", positive),
			arguments(" 12 ", 12),
			arguments(0, positive),
			arguments(-1, positive),
			arguments(1000, 1000),
			arguments(1001, maximum));
	}

	private static Stream<Arguments> _requireTextCases() {
		_Rejection invalid = new _Rejection("title must be a string");
		_Rejection required = new _Rejection("title is required");

		return Stream.of(
			arguments(true, invalid),
			arguments("true", "true"),
			arguments("TRUE", "TRUE"),
			arguments(" true ", " true "),
			arguments("", required),
			arguments(null, required),
			arguments(1, invalid),
			arguments(1.0, invalid),
			arguments(1.1, invalid),
			arguments(1e30, invalid),
			arguments("12", "12"),
			arguments("abc", "abc"),
			arguments("   ", required));
	}

	private static Stream<Arguments> _requireBatchInputCases() {
		_Rejection integer = new _Rejection("count must be an integer");
		_Rejection positive = new _Rejection("count must be greater than 0");
		_Rejection maximum = new _Rejection(
			"count must be less than or equal to 1000");
		_Rejection invalid = new _Rejection("baseName must be a string");
		_Rejection required = new _Rejection("baseName is required");

		return Stream.of(
			arguments(true, "a", integer),
			arguments("true", "a", integer),
			arguments("TRUE", "a", integer),
			arguments(" true ", "a", integer),
			arguments("", "a", positive),
			arguments(null, "a", positive),
			arguments(1, "a", new BatchInput(1, "a")),
			arguments(1.0, "a", new BatchInput(1, "a")),
			arguments(1.1, "a", integer),
			arguments(1.5, "a", integer),
			arguments(Double.NaN, "a", integer),
			arguments(Double.POSITIVE_INFINITY, "a", integer),
			arguments("1.5", "a", integer),
			arguments("1e30", "a", integer),
			arguments(1e30, "a", maximum),
			arguments(-1e30, "a", positive),
			arguments(2147483648L, "a", maximum),
			arguments("2147483648", "a", maximum),
			arguments(-2147483649L, "a", positive),
			arguments("-2147483649", "a", positive),
			arguments(_OVERFLOW, "a", maximum),
			arguments(_OVERFLOW.toString(), "a", maximum),
			arguments(_UNDERFLOW, "a", positive),
			arguments(_UNDERFLOW.toString(), "a", positive),
			arguments("12", "a", new BatchInput(12, "a")),
			arguments("abc", "a", integer),
			arguments("   ", "a", positive),
			arguments(" 12 ", "a", new BatchInput(12, "a")),
			arguments(0, "a", positive),
			arguments(-1, "a", positive),
			arguments(1000, "a", new BatchInput(1000, "a")),
			arguments(1001, "a", maximum),
			arguments(1, true, invalid),
			arguments(1, "true", new BatchInput(1, "true")),
			arguments(1, "TRUE", new BatchInput(1, "TRUE")),
			arguments(1, " true ", new BatchInput(1, " true ")),
			arguments(1, "", required),
			arguments(1, null, required),
			arguments(1, 1, invalid),
			arguments(1, 1.0, invalid),
			arguments(1, 1.1, invalid),
			arguments(1, 1e30, invalid),
			arguments(1, "12", new BatchInput(1, "12")),
			arguments(1, "abc", new BatchInput(1, "abc")),
			arguments(1, " ", required));
	}

	private static Stream<Arguments> _optionalEnumCases() {
		_Rejection invalid = new _Rejection("roleType must be a string");

		return Stream.of(
			arguments(true, invalid),
			arguments("true", new _Rejection("Unknown role type: true")),
			arguments("TRUE", new _Rejection("Unknown role type: TRUE")),
			arguments(" true ", new _Rejection("Unknown role type:  true ")),
			arguments("", RoleType.REGULAR),
			arguments(null, RoleType.REGULAR),
			arguments(1, invalid),
			arguments(1.0, invalid),
			arguments(1.1, invalid),
			arguments(1e30, invalid),
			arguments("12", new _Rejection("Unknown role type: 12")),
			arguments("abc", new _Rejection("Unknown role type: abc")),
			arguments("   ", RoleType.REGULAR),
			arguments("SITE", RoleType.SITE),
			arguments("site", RoleType.SITE));
	}

	private static WorkflowParameterValues _values(String name, Object raw) {
		Map<String, Object> parameters = new HashMap<>();

		parameters.put(name, raw);

		return new WorkflowParameterValues(parameters);
	}

	private static final BigDecimal _FRACTIONAL_DECIMAL = new BigDecimal(
		"1.00000000000000000001");
	private static final BigDecimal _MAX_DECIMAL = new BigDecimal(
		"9223372036854775807");
	private static final BigInteger _OVERFLOW = new BigInteger(
		"9223372036854775808");
	private static final BigInteger _UNDERFLOW = new BigInteger(
		"-9223372036854775809");

	private record _Rejection(String message) {
	}

}
