package com.liferay.support.tools.service;

import com.liferay.portal.kernel.util.LocaleUtil;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

record ArticleDraft(
	Map<Locale, String> titleMap, Map<Locale, String> descriptionMap,
	String content, long ddmStructureId, String ddmStructureKey,
	String ddmTemplateKey) {

	static Map<Locale, String> localized(String[] locales, String value) {
		Map<Locale, String> map = new HashMap<>();

		for (String languageId : locales) {
			map.put(LocaleUtil.fromLanguageId(languageId, false), value);
		}

		return map;
	}

}
