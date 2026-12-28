package com.liferay.support.tools.service;

public enum NamingPolicy {

	DISPLAY, IDENTIFIER, HOST_PREFIX;

	public String resolve(String baseName, int index) {
		if (index < 0) {
			throw new IllegalArgumentException("index must be non-negative");
		}

		long number = index + 1L;

		return switch (this) {
			case DISPLAY -> baseName + " " + number;
			case IDENTIFIER -> baseName + "-" + number;
			case HOST_PREFIX -> number + "-" + baseName;
		};
	}

}
