package com.liferay.support.tools.service;

import com.liferay.dynamic.data.mapping.model.DDMStructure;
import com.liferay.portal.kernel.util.LocaleUtil;
import com.liferay.support.tools.utils.JournalUtils;

import java.util.Locale;

final class StructureTemplateArticleDraftFactory implements ArticleDraftFactory {

	StructureTemplateArticleDraftFactory(
		JournalUtils journalUtils, long groupId, String[] locales,
		DDMStructure ddmStructure, String ddmTemplateKey,
		WebContentBatchSpec spec, StructureFieldValues fieldValues) {

		_journalUtils = journalUtils;
		_groupId = groupId;
		_locales = locales;
		_ddmStructure = ddmStructure;
		_ddmTemplateKey = ddmTemplateKey;
		_spec = spec;
		_fieldValues = fieldValues;
		_defaultLocale = LocaleUtil.fromLanguageId(locales[0]);
	}

	@Override
	public ArticleDraft draft(String title, int index) throws Exception {
		return new ArticleDraft(
			_defaultLocale, title, _spec.batch().baseName(),
			_journalUtils.buildFields(
				_groupId, _ddmStructure, _locales, _fieldValues.forTitle(title)),
			_ddmStructure.getStructureId(),
			_ddmStructure.getStructureKey(), _ddmTemplateKey);
	}

	private final DDMStructure _ddmStructure;
	private final String _ddmTemplateKey;
	private final Locale _defaultLocale;
	private final StructureFieldValues _fieldValues;
	private final long _groupId;
	private final JournalUtils _journalUtils;
	private final String[] _locales;
	private final WebContentBatchSpec _spec;

}
