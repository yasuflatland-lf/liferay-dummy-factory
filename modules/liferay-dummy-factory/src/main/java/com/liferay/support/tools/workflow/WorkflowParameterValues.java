package com.liferay.support.tools.workflow;

import com.liferay.support.tools.service.BatchSpec;

import java.lang.reflect.Array;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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

		if ((value == null) ||
			((value instanceof String string) && string.isBlank())) {

			return defaultValue;
		}

		return _readLong(name, value, "a long");
	}

	public long[] optionalPositiveLongArray(String name) {
		Object value = _parameters.get(name);

		if (value == null) {
			return new long[0];
		}

		List<Object> rawValues = _flattenValues(value);
		List<Long> values = new ArrayList<>();

		for (Object rawValue : rawValues) {
			if (rawValue == null) {
				continue;
			}

			if ((rawValue instanceof String blankString) &&
				blankString.isBlank()) {

				continue;
			}

			if ((rawValue instanceof String string) && string.contains(",")) {
				for (String token : string.split(",")) {
					if (!token.isBlank()) {
						values.add(_positiveLong(name, token.trim()));
					}
				}

				continue;
			}

			values.add(_positiveLong(name, rawValue));
		}

		long[] result = new long[values.size()];

		for (int i = 0; i < values.size(); i++) {
			result[i] = values.get(i);
		}

		return result;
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

		List<String> values = _asStringList(name, value);

		return values.toArray(new String[0]);
	}

	public BatchInput requireBatchInput() {
		return new BatchInput(requireCount(), requireText("baseName"));
	}

	public int requireCount() {
		int count = optionalInt("count", 0);

		BatchSpec.validateCount(count);

		return count;
	}

	public long requirePositiveLong(String name) {
		return _positiveLong(name, _parameters.get(name));
	}

	public long[] requirePositiveLongArray(String name) {
		Object value = get(name);

		if (value == null) {
			throw new IllegalArgumentException(name + " is required");
		}

		List<Long> values = _asLongList(name, value);

		if (values.isEmpty()) {
			throw new IllegalArgumentException(name + " is required");
		}

		long[] result = new long[values.size()];

		for (int i = 0; i < values.size(); i++) {
			long longValue = values.get(i);

			if (longValue <= 0) {
				throw new IllegalArgumentException(
					name + " entries must be positive");
			}

			result[i] = longValue;
		}

		return result;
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

	private int _asInt(String name, Number number) {
		try {
			return new BigDecimal(number.toString()).intValueExact();
		}
		catch (ArithmeticException | NumberFormatException exception) {
			throw _invalid(name, "an integer");
		}
	}

	private long _asLong(String name, Number number) {
		try {
			return new BigDecimal(number.toString()).longValueExact();
		}
		catch (ArithmeticException | NumberFormatException exception) {
			throw _invalid(name, "an integer");
		}
	}

	private List<Long> _asLongList(String name, Object value) {
		List<Object> rawValues = _flattenValues(value);
		List<Long> values = new ArrayList<>(rawValues.size());

		for (Object rawValue : rawValues) {
			if ((rawValue instanceof String string) && string.contains(",")) {
				for (String token : string.split(",")) {
					if (!token.isBlank()) {
						values.add(_readLong(name, token.trim(), "a long"));
					}
				}

				continue;
			}

			values.add(_readLong(name, rawValue, "a long"));
		}

		return values;
	}

	private List<String> _asStringList(String name, Object value) {
		List<Object> rawValues = _flattenValues(value);
		List<String> strings = new ArrayList<>(rawValues.size());

		for (Object rawValue : rawValues) {
			if (rawValue == null) {
				continue;
			}

			if (rawValue instanceof String string) {
				if (string.contains(",")) {
					for (String token : string.split(",")) {
						if (!token.isBlank()) {
							strings.add(token.trim());
						}
					}

					continue;
				}

				if (!string.isBlank()) {
					strings.add(string);
				}

				continue;
			}

			throw _invalid(name, "a string or string array");
		}

		return strings;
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

	private long _positiveLong(String name, Object value) {
		if ((value == null) ||
			((value instanceof String string) && string.isBlank())) {

			throw new IllegalArgumentException(name + " must be positive");
		}

		long longValue = _readLong(name, value, "a positive long");

		if (longValue <= 0) {
			throw new IllegalArgumentException(name + " must be positive");
		}

		return longValue;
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

	@FunctionalInterface
	public interface EnumParser<T> {

		public T parse(String value);

	}

	private final Map<String, Object> _parameters;

}
