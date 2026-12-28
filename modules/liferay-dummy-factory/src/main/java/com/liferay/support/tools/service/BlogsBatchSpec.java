package com.liferay.support.tools.service;

/**
 * Liferay rejects blog entries without content. The compact constructor
 * normalises null subtitle, description and trackbackURLs to empty values.
 */
public record BlogsBatchSpec(
	BatchSpec batch,
	long groupId,
	String content,
	String subtitle,
	String description,
	boolean allowPingbacks,
	boolean allowTrackbacks,
	String[] trackbackURLs) {

	public BlogsBatchSpec {
		if ((content == null) || content.isBlank()) {
			throw new IllegalArgumentException("content is required");
		}

		subtitle = (subtitle == null) ? "" : subtitle;
		description = (description == null) ? "" : description;
		trackbackURLs = _nullToEmpty(trackbackURLs);
	}

	private static String[] _nullToEmpty(String[] array) {
		return (array == null) ? new String[0] : array;
	}

}
