/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.rules.ExternalResource;
import org.slf4j.LoggerFactory;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

/** Captures the diagnostics of the selected classes for one test. */
final class TestLog extends ExternalResource {
	private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
	private final List<Logger> loggers = new ArrayList<>();

	TestLog(Class<?>... sources) {
		for (Class<?> source : sources) {
			loggers.add((Logger) LoggerFactory.getLogger(source));
		}
	}

	@Override
	protected void before() {
		appender.start();
		loggers.forEach(logger -> logger.addAppender(appender));
	}

	@Override
	protected void after() {
		loggers.forEach(logger -> logger.detachAppender(appender));
		appender.stop();
	}

	List<String> messages(Level level) {
		return appender.list.stream().filter(event -> event.getLevel() == level)
				.map(ILoggingEvent::getFormattedMessage).collect(Collectors.toList());
	}
}
