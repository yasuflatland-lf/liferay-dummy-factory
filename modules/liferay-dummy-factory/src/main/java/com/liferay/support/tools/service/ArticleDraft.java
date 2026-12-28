package com.liferay.support.tools.service;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

record ArticleDraft(
	Map<Locale, String> titleMap, Map<Locale, String> descriptionMap,
	String content, long ddmStructureId, String ddmStructureKey,
	String ddmTemplateKey) {

	ArticleDraft(
		Locale locale, String title, String description, String content,
		long ddmStructureId, String ddmStructureKey, String ddmTemplateKey) {

		this(
			_localized(locale, title), _localized(locale, description), content,
			ddmStructureId, ddmStructureKey, ddmTemplateKey);
	}

	private static Map<Locale, String> _localized(Locale locale, String value) {
		Map<Locale, String> map = new HashMap<>();

		map.put(locale, value);

		return map;
	}

}
