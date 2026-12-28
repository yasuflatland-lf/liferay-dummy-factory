package com.liferay.support.tools.service;

import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

final class CapturedLog implements AutoCloseable {

	CapturedLog(Class<?> loggerClass, Level level) {
		_logger = (Logger)LogManager.getLogger(loggerClass.getName());
		_originalLevel = _logger.getLevel();

		_appender.start();
		_logger.addAppender(_appender);
		_logger.setLevel(level);
	}

	@Override
	public void close() {
		_logger.removeAppender(_appender);
		_logger.setLevel(_originalLevel);
		_appender.stop();
	}

	List<LogEvent> events() {
		return _events;
	}

	private final AbstractAppender _appender = new AbstractAppender(
		"CapturedLog", null, null, false, Property.EMPTY_ARRAY) {

		@Override
		public void append(LogEvent event) {
			_events.add(event.toImmutable());
		}

	};

	private final List<LogEvent> _events = new ArrayList<>();
	private final Logger _logger;
	private final Level _originalLevel;

}
