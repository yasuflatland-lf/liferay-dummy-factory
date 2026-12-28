package com.liferay.support.tools.service;

import com.liferay.dynamic.data.mapping.model.DDMStructure;
import com.liferay.portal.kernel.util.LocaleUtil;
import com.liferay.support.tools.constants.LDFPortletKeys;
import com.liferay.support.tools.service.image.ImageSource;
import com.liferay.support.tools.utils.JournalUtils;
import com.liferay.support.tools.utils.RandomizeContentGenerator;

import java.util.Locale;

final class DummyArticleDraftFactory implements ArticleDraftFactory {

	DummyArticleDraftFactory(
		JournalUtils journalUtils,
		RandomizeContentGenerator randomizeContentGenerator,
		ImageSource imageSource, long groupId, String[] locales,
		DDMStructure ddmStructure, WebContentBatchSpec spec) {

		_journalUtils = journalUtils;
		_randomizeContentGenerator = randomizeContentGenerator;
		_imageSource = imageSource;
		_groupId = groupId;
		_locales = locales;
		_ddmStructure = ddmStructure;
		_spec = spec;
		_defaultLocale = LocaleUtil.fromLanguageId(locales[0], false);
	}

	@Override
	public ArticleDraft draft(String title, int index) throws Exception {
		String language = _defaultLocale.getLanguage();
		String randomTitle =
			_randomizeContentGenerator.generateRandomTitleString(
				language, _spec.titleWords());

		if (_spec.batch().count() > 1) {
			randomTitle = randomTitle + " " + (index + 1);
		}

		String mergedLinks = WebContentCreator.resolveImageLinks(
			_randomizeContentGenerator, _imageSource, _spec.linkLists(),
			_spec.randomAmount());

		String randomArticle = _randomizeContentGenerator.generateRandomContents(
			language, _spec.totalParagraphs(), _spec.randomAmount(),
			mergedLinks);

		return new ArticleDraft(
			ArticleDraft.localized(_locales, randomTitle),
			ArticleDraft.localized(_locales, _spec.batch().baseName()),
			_journalUtils.buildFields(_groupId, _locales, randomArticle),
			_ddmStructure.getStructureId(),
			LDFPortletKeys.DDM_STRUCTURE_KEY, LDFPortletKeys.DDM_STRUCTURE_KEY);
	}

	private final DDMStructure _ddmStructure;
	private final Locale _defaultLocale;
	private final long _groupId;
	private final ImageSource _imageSource;
	private final JournalUtils _journalUtils;
	private final String[] _locales;
	private final RandomizeContentGenerator _randomizeContentGenerator;
	private final WebContentBatchSpec _spec;

}
