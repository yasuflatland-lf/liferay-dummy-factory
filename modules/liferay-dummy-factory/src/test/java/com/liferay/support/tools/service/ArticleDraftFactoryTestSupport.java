package com.liferay.support.tools.service;

import static com.liferay.support.tools.workflow.adapter.TestModelProxyUtil.proxy;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.liferay.dynamic.data.mapping.model.DDMStructure;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.portal.kernel.language.Language;
import com.liferay.portal.kernel.language.LanguageUtil;
import com.liferay.portal.kernel.util.LocaleThreadLocal;
import com.liferay.support.tools.utils.JournalUtils;

import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

abstract class ArticleDraftFactoryTestSupport {

	@BeforeEach
	void setUpLocale() {
		_previousLanguage = LanguageUtil.getLanguage();
		new LanguageUtil().setLanguage(
			proxy(Language.class, Map.of("isAvailableLocale", true)));
		_locale = LocaleThreadLocal.setDefaultLocaleWithSafeCloseable(Locale.US);
	}

	@AfterEach
	void restoreLocale() {
		new LanguageUtil().setLanguage(_previousLanguage);
		_locale.close();
	}

	JournalUtils journalUtils(String expectedBody, String[] expectedLocales) {
		String[] expected = expectedLocales.clone();

		return new JournalUtils() {

			@Override
			public String buildFields(long groupId, String[] locales, String body) {
				assertEquals(20L, groupId);
				assertArrayEquals(expected, locales);
				assertEquals(expectedBody, body);

				return "body XML";
			}

		};
	}

	final DDMStructure siteStructure = proxy(
		DDMStructure.class,
		Map.of("getStructureId", 40L, "getStructureKey", "news"));

	private SafeCloseable _locale;
	private Language _previousLanguage;

}
