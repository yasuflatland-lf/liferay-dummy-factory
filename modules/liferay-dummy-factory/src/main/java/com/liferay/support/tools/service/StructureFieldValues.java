package com.liferay.support.tools.service;

import com.liferay.dynamic.data.mapping.form.field.type.constants.DDMFormFieldTypeConstants;
import com.liferay.dynamic.data.mapping.model.DDMFormField;
import com.liferay.dynamic.data.mapping.model.DDMFormFieldOptions;
import com.liferay.portal.kernel.json.JSONUtil;
import com.liferay.portal.kernel.util.HtmlUtil;

import java.io.Serializable;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

final class StructureFieldValues {

	StructureFieldValues(long ddmStructureId, List<DDMFormField> ddmFormFields) {
		for (DDMFormField field : ddmFormFields) {
			_addField(ddmStructureId, field);
		}
	}

	Map<String, Serializable> forTitle(String title) {
		Map<String, Serializable> values = new LinkedHashMap<>();

		_generators.forEach(
			(name, generator) -> values.put(name, generator.apply(title)));

		return values;
	}

	private boolean _addField(long ddmStructureId, DDMFormField field) {
		boolean required = !field.isTransient() && field.isRequired();

		_generators.put(
			field.getName(),
			required ? _generator(ddmStructureId, field) : title -> "");

		boolean hasRequiredField = required;

		for (DDMFormField child : field.getNestedDDMFormFields()) {
			hasRequiredField |= _addField(ddmStructureId, child);
		}

		if (field.isTransient() && !hasRequiredField) {
			_generators.remove(field.getName());
		}

		return hasRequiredField;
	}

	private UnaryOperator<String> _generator(
		long ddmStructureId, DDMFormField field) {

		switch (field.getType()) {
			case DDMFormFieldTypeConstants.TEXT:
				return UnaryOperator.identity();
			case DDMFormFieldTypeConstants.RICH_TEXT:
				return title -> "<p>" + HtmlUtil.escape(title) + "</p>";
			case DDMFormFieldTypeConstants.NUMERIC:
				return title -> "1";
			case DDMFormFieldTypeConstants.DATE:
				return title -> "1970-01-01";
			case DDMFormFieldTypeConstants.CHECKBOX:
				return title -> "false";
			case DDMFormFieldTypeConstants.COLOR:
				return title -> "#000000";
			case DDMFormFieldTypeConstants.SELECT:
			case DDMFormFieldTypeConstants.RADIO:
			case DDMFormFieldTypeConstants.CHECKBOX_MULTIPLE:
				DDMFormFieldOptions options = field.getDDMFormFieldOptions();

				if ((options == null) || options.getOptionsValues().isEmpty()) {
					break;
				}

				String optionValue = options.getOptionsValues().iterator().next();

				if (DDMFormFieldTypeConstants.RADIO.equals(field.getType())) {
					return title -> optionValue;
				}

				String array = JSONUtil.put(optionValue).toString();

				return title -> array;
		}

		throw new IllegalArgumentException(
			"ddmStructureId " + ddmStructureId + " has a required field '" +
				field.getName() + "' of type '" + field.getType() +
					"' that cannot be generated");
	}

	private final Map<String, UnaryOperator<String>> _generators =
		new LinkedHashMap<>();

}
