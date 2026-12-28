package com.liferay.support.tools.service;

import com.liferay.dynamic.data.mapping.model.DDMStructure;
import com.liferay.support.tools.constants.LDFPortletKeys;
import com.liferay.support.tools.utils.JournalUtils;

final class SimpleArticleDraftFactory implements ArticleDraftFactory {

	SimpleArticleDraftFactory(
		JournalUtils journalUtils, long groupId, String[] locales,
		DDMStructure ddmStructure, WebContentBatchSpec spec) {

		_journalUtils = journalUtils;
		_groupId = groupId;
		_locales = locales;
		_ddmStructure = ddmStructure;
		_spec = spec;
	}

	@Override
	public ArticleDraft draft(String title, int index) throws Exception {
		return new ArticleDraft(
			ArticleDraft.localized(_locales, title),
			ArticleDraft.localized(_locales, _spec.batch().baseName()),
			_journalUtils.buildFields(_groupId, _locales, _spec.baseArticle()),
			_ddmStructure.getStructureId(),
			LDFPortletKeys.DDM_STRUCTURE_KEY, LDFPortletKeys.DDM_STRUCTURE_KEY);
	}

	private final DDMStructure _ddmStructure;
	private final long _groupId;
	private final JournalUtils _journalUtils;
	private final String[] _locales;
	private final WebContentBatchSpec _spec;

}
