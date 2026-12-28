package com.liferay.support.tools.workflow;

import com.liferay.support.tools.service.BatchSpec;

import java.lang.reflect.Array;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

public class WorkflowParameterValues {

	public WorkflowParameterValues(Map<String, Object> parameters) {
		_parameters = new LinkedHashMap<>(
			(parameters == null) ? Map.of() : parameters);
	}

	public Object get(String name) {
		return _parameters.get(name);
	}

	public int optionalInt(String name, int defaultValue) {
		Object value = _parameters.get(name);

		if (value == null) {
			return defaultValue;
		}

		if (value instanceof Number number) {
			return _asInt(name, number);
		}

		if (value instanceof String string) {
			if (string.isBlank()) {
				return defaultValue;
			}

			try {
				return Integer.parseInt(string.trim());
			}
			catch (NumberFormatException numberFormatException) {
				throw _invalid(name, "an integer");
			}
		}

		throw _invalid(name, "an integer");
	}

	public boolean optionalBoolean(String name, boolean defaultValue) {
		Object value = _parameters.get(name);

		if (value == null) {
			return defaultValue;
		}

		if (value instanceof Boolean booleanValue) {
			return booleanValue;
		}

		if (value instanceof String string) {
			if (string.isBlank()) {
				return defaultValue;
			}

			if (string.equalsIgnoreCase("true")) {
				return true;
			}

			if (string.equalsIgnoreCase("false")) {
				return false;
			}
		}

		throw _invalid(name, "a boolean");
	}

	public <T> T optionalEnum(
		String name, EnumParser<T> enumParser, T defaultValue) {

		String value = optionalString(name, null);

		if ((value == null) || value.isBlank()) {
			return defaultValue;
		}

		return enumParser.parse(value);
	}

	public long optionalLong(String name, long defaultValue) {
		Object value = _parameters.get(name);

		if (_isNullOrBlank(value)) {
			return defaultValue;
		}

		return _readLong(name, value, "a long");
	}

	public long[] optionalPositiveLongArray(String name) {
		Object value = _parameters.get(name);

		if (_isNullOrBlank(value)) {
			return new long[0];
		}

		return _arrayValues(value).mapToLong(
			rawValue -> _positiveLong(name, rawValue)
		).toArray();
	}

	public String optionalString(String name, String defaultValue) {
		Object value = _parameters.get(name);

		if (value == null) {
			return defaultValue;
		}

		if (value instanceof String string) {
			return string;
		}

		throw _invalid(name, "a string");
	}

	public String[] optionalStringArray(String name) {
		Object value = get(name);

		if (value == null) {
			return new String[0];
		}

		return _arrayValues(value).filter(
			rawValue -> !_isNullOrBlank(rawValue)
		).map(
			rawValue -> {
				if (rawValue instanceof String string) {
					return string;
				}

				throw _invalid(name, "a string or string array");
			}
		).toArray(
			String[]::new
		);
	}

	public BatchInput requireBatchInput() {
		return new BatchInput(requireCount(), requireText("baseName"));
	}

	public int requireCount() {
		int count = _readCount(_parameters.get("count"));

		BatchSpec.validateCount(count);

		return count;
	}

	public long requirePositiveLong(String name) {
		return _positiveLong(name, _parameters.get(name));
	}

	public long[] requirePositiveLongArray(String name) {
		long[] values = optionalPositiveLongArray(name);

		if (values.length == 0) {
			throw new IllegalArgumentException(name + " is required");
		}

		return values;
	}

	public String requireText(String name) {
		String value = optionalString(name, null);

		if ((value == null) || value.isBlank()) {
			throw new IllegalArgumentException(name + " is required");
		}

		return value;
	}

	public record BatchInput(int count, String baseName) {
	}

	private Stream<?> _arrayValues(Object value) {
		if (value instanceof String) {
			return _splitCommas(value);
		}

		return _flattenValues(value).stream();
	}

	private BigDecimal _asBigDecimal(Number number) {
		if ((number instanceof Double) || (number instanceof Float)) {
			// Floating-point toString() can round the exact integer value.
			return new BigDecimal(number.doubleValue());
		}

		return new BigDecimal(number.toString());
	}

	private int _asInt(String name, Number number) {
		try {
			return _asBigDecimal(number).intValueExact();
		}
		catch (ArithmeticException | NumberFormatException exception) {
			throw _invalid(name, "an integer");
		}
	}

	private long _asLong(String name, Number number) {
		try {
			return _asBigDecimal(number).longValueExact();
		}
		catch (ArithmeticException | NumberFormatException exception) {
			throw _invalid(name, "an integer");
		}
	}

	private List<Object> _flattenValues(Object value) {
		if (value instanceof Collection<?> collection) {
			return new ArrayList<>(collection);
		}

		if ((value != null) && value.getClass().isArray()) {
			int length = Array.getLength(value);
			List<Object> values = new ArrayList<>(length);

			for (int i = 0; i < length; i++) {
				values.add(Array.get(value, i));
			}

			return values;
		}

		return List.of(value);
	}

	private IllegalArgumentException _invalid(String name, String expectedType) {
		return new IllegalArgumentException(name + " must be " + expectedType);
	}

	private boolean _isNullOrBlank(Object value) {
		return (value == null) ||
			((value instanceof String string) && string.isBlank());
	}

	private long _positiveLong(String name, Object value) {
		if (_isNullOrBlank(value)) {
			throw new IllegalArgumentException(name + " must be positive");
		}

		long longValue = _readLong(name, value, "a positive long");

		if (longValue <= 0) {
			throw new IllegalArgumentException(name + " must be positive");
		}

		return longValue;
	}

	private int _readCount(Object value) {
		if (_isNullOrBlank(value)) {
			return 0;
		}

		try {
			BigDecimal count;

			if (value instanceof Number number) {
				count = _asBigDecimal(number);

				if (count.stripTrailingZeros().scale() > 0) {
					throw _invalid("count", "an integer");
				}
			}
			else if (value instanceof String string) {
				count = new BigDecimal(new BigInteger(string.trim()));
			}
			else {
				throw _invalid("count", "an integer");
			}

			return count.max(
				BigDecimal.valueOf(Integer.MIN_VALUE)
			).min(
				BigDecimal.valueOf(Integer.MAX_VALUE)
			).intValueExact();
		}
		catch (NumberFormatException numberFormatException) {
			throw _invalid("count", "an integer");
		}
	}

	private long _readLong(String name, Object value, String expectedType) {
		if (value instanceof Number number) {
			return _asLong(name, number);
		}

		if (value instanceof String string) {
			try {
				return Long.parseLong(string.trim());
			}
			catch (NumberFormatException numberFormatException) {
				throw _invalid(name, expectedType);
			}
		}

		throw _invalid(name, expectedType);
	}

	private Stream<?> _splitCommas(Object rawValue) {
		if ((rawValue instanceof String string) && string.contains(",")) {
			return Arrays.stream(
				string.split(",")
			).filter(
				token -> !token.isBlank()
			).map(
				String::trim
			);
		}

		return Stream.of(rawValue);
	}

	@FunctionalInterface
	public interface EnumParser<T> {

		public T parse(String value);

	}

	private final Map<String, Object> _parameters;

}
