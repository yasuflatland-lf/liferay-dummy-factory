package com.liferay.support.tools.utils;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.liferay.dynamic.data.mapping.model.DDMStructure;
import com.liferay.dynamic.data.mapping.service.DDMStructureLocalService;
import com.liferay.dynamic.data.mapping.storage.Fields;
import com.liferay.journal.util.JournalConverter;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.portal.kernel.language.Language;
import com.liferay.portal.kernel.language.LanguageUtil;
import com.liferay.portal.kernel.util.LocaleThreadLocal;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.portal.kernel.util.PortalUtil;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

import java.io.Serializable;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;

import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class JournalUtilsTest {

	@BeforeEach
	void setUp() throws ReflectiveOperationException {
		_previousLanguage = LanguageUtil.getLanguage();
		new LanguageUtil().setLanguage(
			TestModelProxyUtil.proxy(
				Language.class, Map.of("isAvailableLocale", true)));
		_previousPortal = PortalUtil.getPortal();
		_previousLocale = Locale.getDefault();
		Locale.setDefault(Locale.US);
		_locale = LocaleThreadLocal.setDefaultLocaleWithSafeCloseable(
			Locale.US);
		new PortalUtil().setPortal(
			TestModelProxyUtil.proxy(
				Portal.class, Map.of("getClassNameId", 1L)));

		_inject("_ddmLocalUtil", new DDMLocalUtil());
		_inject(
			"_ddmStructureLocalService",
			TestModelProxyUtil.proxy(
				DDMStructureLocalService.class,
				Map.of("getStructure", _structure)));
		_inject(
			"_journalConverter",
			Proxy.newProxyInstance(
				JournalConverter.class.getClassLoader(),
				new Class<?>[] {JournalConverter.class},
				(proxy, method, args) -> {
					assertEquals("getContent", method.getName());
					_fields = (Fields)args[1];

					return "xml";
				}));
	}

	@AfterEach
	void tearDown() {
		new LanguageUtil().setLanguage(_previousLanguage);
		new PortalUtil().setPortal(_previousPortal);
		_locale.close();
		Locale.setDefault(_previousLocale);
	}

	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void usesJapaneseForContent(boolean structured) throws Exception {
		_assertFields(structured, Locale.JAPAN, "ja_JP");
	}

	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void usesFirstExplicitLocale(boolean structured) throws Exception {
		_assertFields(structured, Locale.FRANCE, "fr_FR", "en_US");
	}

	@Test
	void preservesSuppliedValuesAndDisplayOrder() throws Exception {
		Map<String, Serializable> values = new LinkedHashMap<>();

		values.put("Section", "");
		values.put("Title", "A & <B>");
		values.put("Body", "<p>A &amp; B</p>");
		values.put("Choice", "[\"first\"]");
		values.put("Date", "1970-01-01");
		values.put("Enabled", "false");

		_utils.buildFields(20L, _structure, new String[] {"en_US"}, values);

		values.forEach(
			(name, value) -> assertEquals(
				List.of(value), _fields.get(name).getValues(Locale.US), name));

		var fieldsDisplay = _fields.get("_fieldsDisplay");
		String display = (String)fieldsDisplay.getValue(
			fieldsDisplay.getDefaultLocale(), 0);

		assertEquals(
			List.copyOf(values.keySet()),
			Arrays.stream(display.split(",")).map(
				entry -> entry.substring(0, entry.indexOf("_INSTANCE_"))
			).toList());
	}

	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void keepsExplicitLocaleWhenCompanyRejectsIt(boolean structured)
		throws Exception {

		new LanguageUtil().setLanguage(
			TestModelProxyUtil.proxy(
				Language.class, Map.of("isAvailableLocale", false)));

		_assertFields(structured, Locale.FRANCE, "fr_FR");
	}

	private void _assertFields(
			boolean structured, Locale expected, String... locales)
		throws Exception {

		if (structured) {
			_utils.buildFields(20L, _structure, locales, Map.of("content", ""));
		}
		else {
			_utils.buildFields(20L, locales, "body");
		}

		assertEquals(Set.of("content", "_fieldsDisplay"), _fields.getNames());
		Map<Locale, List<String>> values = new HashMap<>();

		for (String languageId : locales) {
			values.put(
				Locale.forLanguageTag(languageId.replace('_', '-')),
				List.of(structured ? "" : "body"));
		}

		var fieldsDisplay = _fields.get("_fieldsDisplay");

		assertAll(
			() -> assertEquals(expected, _fields.getDefaultLocale()),
			() -> assertEquals(
				expected, _fields.get("content").getDefaultLocale(), "content"),
			() -> assertEquals(values, _fields.get("content").getValuesMap()),
			() -> assertFalse(
				fieldsDisplay.getValues(
					fieldsDisplay.getDefaultLocale()).isEmpty()));
	}

	private void _inject(String name, Object value)
		throws ReflectiveOperationException {

		Field field = JournalUtils.class.getDeclaredField(name);

		field.setAccessible(true);
		field.set(_utils, value);
	}

	private Fields _fields;
	private SafeCloseable _locale;
	private Language _previousLanguage;
	private Locale _previousLocale;
	private Portal _previousPortal;
	private final DDMStructure _structure = TestModelProxyUtil.proxy(
		DDMStructure.class,
		Map.of("getStructureId", 40L, "getFieldNames", Set.of("content")));
	private final JournalUtils _utils = new JournalUtils();

}
