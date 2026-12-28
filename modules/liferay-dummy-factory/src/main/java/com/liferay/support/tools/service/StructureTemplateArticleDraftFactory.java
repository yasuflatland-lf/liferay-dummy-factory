package com.liferay.support.tools.service;

import com.liferay.dynamic.data.mapping.model.DDMStructure;
import com.liferay.support.tools.utils.JournalUtils;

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
	}

	@Override
	public ArticleDraft draft(String title, int index) throws Exception {
		return new ArticleDraft(
			ArticleDraft.localized(_locales, title),
			ArticleDraft.localized(_locales, _spec.batch().baseName()),
			_journalUtils.buildFields(
				_groupId, _ddmStructure, _locales, _fieldValues.forTitle(title)),
			_ddmStructure.getStructureId(),
			_ddmStructure.getStructureKey(), _ddmTemplateKey);
	}

	private final DDMStructure _ddmStructure;
	private final String _ddmTemplateKey;
	private final StructureFieldValues _fieldValues;
	private final long _groupId;
	private final JournalUtils _journalUtils;
	private final String[] _locales;
	private final WebContentBatchSpec _spec;

}
