package com.liferay.support.tools.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.liferay.dynamic.data.mapping.model.DDMFormField;
import com.liferay.portal.kernel.json.JSONFactory;
import com.liferay.portal.kernel.json.JSONFactoryUtil;
import com.liferay.support.tools.workflow.adapter.TestJsonObjects;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class StructureFieldValuesTest {

	@ParameterizedTest
	@MethodSource("_types")
	void generatesRequiredValuesAndLeavesOptionalFieldsEmpty(
		String type, String expected) {

		DDMFormField required = _field("Required", type, true);
		DDMFormField optional = _field("Optional", type, false);

		for (DDMFormField field : List.of(required, optional)) {
			field.getDDMFormFieldOptions().addOption("z\"first");
			field.getDDMFormFieldOptions().addOption("another");
		}

		JSONFactory previous = JSONFactoryUtil.getJSONFactory();

		try {
			new JSONFactoryUtil().setJSONFactory(
				TestModelProxyUtil.proxy(
					JSONFactory.class,
					Map.of("createJSONArray", TestJsonObjects.stringArray())));

			StructureFieldValues values = new StructureFieldValues(
				40L, List.of(required, optional));

			assertEquals(
				Map.of("Required", expected, "Optional", ""),
				values.forTitle("A & <B>"));
		}
		finally {
			new JSONFactoryUtil().setJSONFactory(previous);
		}
	}

	@Test
	void includesBothFieldsetsBeforeRequiredDescendant() {
		DDMFormField outer = new DDMFormField("Outer", "fieldset");
		DDMFormField inner = new DDMFormField("Inner", "fieldset");

		inner.addNestedDDMFormField(_field("Heading", "text", true));
		outer.addNestedDDMFormField(inner);

		StructureFieldValues values = new StructureFieldValues(
			40L, List.of(outer));

		var fields = values.forTitle("Title");

		assertEquals(
			List.of("Outer", "Inner", "Heading"), List.copyOf(fields.keySet()));
		assertEquals(
			Map.of("Outer", "", "Inner", "", "Heading", "Title"), fields);
	}

	@Test
	void omitsRequiredTransientParentButKeepsItsOptionalChildren() {
		DDMFormField parent = new DDMFormField("Group", "fieldset");

		parent.setRequired(true);
		parent.addNestedDDMFormField(_field("Photo", "image", false));
		parent.addNestedDDMFormField(_field("Choice", "select", false));

		StructureFieldValues values = new StructureFieldValues(
			40L, List.of(parent));

		assertEquals(
			Map.of("Photo", "", "Choice", ""), values.forTitle("Title"));
	}

	@ParameterizedTest
	@ValueSource(strings = {"image", "document_library", "grid"})
	void rejectsUnsupportedRequiredFieldsEvenWhenNested(String type) {
		DDMFormField field = _field("Detail", type, true);

		_assertRejected(field, type);

		DDMFormField parent = new DDMFormField("Group", "fieldset");

		parent.addNestedDDMFormField(field);
		_assertRejected(parent, type);
	}

	@ParameterizedTest
	@ValueSource(strings = {"select", "radio", "checkbox_multiple"})
	void rejectsRequiredChoicesWithEmptyOrMissingOptions(String type) {
		DDMFormField field = _field("Detail", type, true);

		_assertRejected(field, type);
		field.setDDMFormFieldOptions(null);
		_assertRejected(field, type);
	}

	private static void _assertRejected(DDMFormField field, String type) {
		IllegalArgumentException error = assertThrows(
			IllegalArgumentException.class,
			() -> new StructureFieldValues(40L, List.of(field)));

		assertEquals(
			"ddmStructureId 40 has a required field 'Detail' of type '" +
				type + "' that cannot be generated",
			error.getMessage());
	}

	private static DDMFormField _field(
		String name, String type, boolean required) {

		DDMFormField field = new DDMFormField(name, type);

		field.setDataType("string");
		field.setRequired(required);

		return field;
	}

	private static Stream<Arguments> _types() {
		return Stream.of(
			Arguments.of("text", "A & <B>"),
			Arguments.of("rich_text", "<p>A &amp; &lt;B&gt;</p>"),
			Arguments.of("numeric", "1"), Arguments.of("date", "1970-01-01"),
			Arguments.of("checkbox", "false"),
			Arguments.of("select", "[\"z\\\"first\"]"),
			Arguments.of("radio", "z\"first"),
			Arguments.of("checkbox_multiple", "[\"z\\\"first\"]"),
			Arguments.of("color", "#000000"));
	}

}
