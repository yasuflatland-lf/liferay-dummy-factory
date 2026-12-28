package com.liferay.support.tools.service;

public enum WebContentMode {

	SIMPLE(0), DUMMY(1), STRUCTURE_TEMPLATE(2);

	public static WebContentMode fromCode(int code) {
		for (WebContentMode mode : values()) {
			if (mode.code() == code) {
				return mode;
			}
		}

		throw new IllegalArgumentException("Unknown createContentsType: " + code);
	}

	public int code() {
		return _code;
	}

	WebContentMode(int code) {
		_code = code;
	}

	private final int _code;

}
