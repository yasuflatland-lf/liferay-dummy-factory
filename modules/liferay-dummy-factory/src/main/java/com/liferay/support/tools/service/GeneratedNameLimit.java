package com.liferay.support.tools.service;

import com.liferay.portal.kernel.model.ModelHintsUtil;

/**
 * Liferay silently trims MBMessage subjects, losing the number. Overlong
 * company identifiers would fail partway through the batch.
 */
final class GeneratedNameLimit {

	static void validate(
		String field, String longestValue, Class<?> modelClass,
		String modelField) {

		int max = ModelHintsUtil.getMaxLength(modelClass.getName(), modelField);

		if (longestValue.length() > max) {
			throw new IllegalArgumentException(
				field + " is too long: the longest generated value has " +
					longestValue.length() + " characters, the limit is " + max);
		}
	}

	private GeneratedNameLimit() {
	}

}
