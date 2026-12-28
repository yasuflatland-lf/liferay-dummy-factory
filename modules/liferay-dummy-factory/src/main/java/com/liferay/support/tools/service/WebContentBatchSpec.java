package com.liferay.support.tools.service;

import java.util.HashSet;
import java.util.Set;

public record WebContentBatchSpec(
	BatchSpec batch,
	long[] groupIds,
	long folderId,
	String[] locales,
	boolean neverExpire,
	boolean neverReview,
	WebContentMode mode,
	String baseArticle,
	int titleWords,
	int totalParagraphs,
	int randomAmount,
	String linkLists,
	long ddmStructureId,
	long ddmTemplateId,
	AssetTagNames tags) {

	public WebContentBatchSpec {
		groupIds = (groupIds == null) ? new long[0] : groupIds;
		locales = (locales == null) ? new String[0] : locales;
		baseArticle = (baseArticle == null) ? "" : baseArticle;
		linkLists = (linkLists == null) ? "" : linkLists;
		tags = (tags == null) ? AssetTagNames.EMPTY : tags;

		if ((long)batch.count() * groupIds.length > BatchSpec.MAX_COUNT) {
			throw new IllegalArgumentException(
				"count multiplied by the number of groupIds must be less " +
					"than or equal to " + BatchSpec.MAX_COUNT);
		}

		Set<String> languageIds = new HashSet<>();

		for (String languageId : locales) {
			if ((languageId == null) || languageId.isBlank() ||
				!languageIds.add(languageId)) {

				throw new IllegalArgumentException(
					"locales entries must be non-blank and unique");
			}
		}

		if (mode == null) {
			throw new IllegalArgumentException("mode is required");
		}

		if ((mode == WebContentMode.SIMPLE) && baseArticle.isBlank()) {
			throw new IllegalArgumentException(
				"baseArticle is required when createContentsType is 0");
		}

		if (mode == WebContentMode.DUMMY) {
			if (titleWords < 1) {
				throw new IllegalArgumentException(
					"titleWords must be greater than 0");
			}

			if (totalParagraphs < 1) {
				throw new IllegalArgumentException(
					"totalParagraphs must be greater than 0");
			}

			if (randomAmount < 0) {
				throw new IllegalArgumentException(
					"randomAmount must be greater than or equal to 0");
			}
		}

		if (mode == WebContentMode.STRUCTURE_TEMPLATE) {
			if (ddmStructureId <= 0) {
				throw new IllegalArgumentException(
					"ddmStructureId must be a positive number");
			}

			if (ddmTemplateId <= 0) {
				throw new IllegalArgumentException(
					"ddmTemplateId must be a positive number");
			}
		}
	}

}
