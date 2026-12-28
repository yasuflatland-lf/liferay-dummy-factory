package com.liferay.support.tools.service;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.liferay.support.tools.service.BatchRunner.SkipRule;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.junit.jupiter.api.Test;

class BatchRunnerTest {

	@Test
	void createsDisplayNamesInSeparateTransactions() throws Throwable {
		_assertSuccess(NamingPolicy.DISPLAY, List.of("Foo 1", "Foo 2", "Foo 3"));
	}

	@Test
	void usesIdentifierPolicyWhenRequested() throws Throwable {
		_assertSuccess(
			NamingPolicy.IDENTIFIER, List.of("Foo-1", "Foo-2", "Foo-3"));
	}

	@Test
	void stopsAndReportsOnlyCommittedEntities() throws Throwable {
		BatchResult<String> result = _run(
			4, SkipRule.NONE, Map.of(2, new Exception("boom")));

		assertFalse(result.success());
		assertEquals(2, result.count());
		assertEquals(4, result.requested());
		assertEquals(0, result.skipped());
		assertEquals(List.of("Foo 1", "Foo 2"), result.items());
		assertEquals(
			"Created 2 of 4 vocabularies; 'Foo 3' failed: boom", result.error());
		assertEquals(List.of(0, 1, 2), _indexes);
		assertEquals(3, _transactions);
		assertEquals(List.of("1/4", "2/4"), _progress);
	}

	@Test
	void skipsPlainThrowableByItsOriginalType() throws Throwable {
		BatchResult<String> result = _run(
			3, SkipRule.of(Signal.class), Map.of(1, new Signal("duplicate")));

		assertFalse(result.success());
		assertEquals(2, result.count());
		assertEquals(3, result.requested());
		assertEquals(1, result.skipped());
		assertEquals(List.of("Foo 1", "Foo 3"), result.items());
		assertEquals(
			"Created 2 of 3 vocabularies; 1 skipped " +
				"(last: 'Foo 2' Signal: duplicate).",
			result.error());
	}

	@Test
	void reportsOriginalTypeForPlainThrowableWithoutMessage() throws Throwable {
		BatchResult<String> result = _run(
			3, SkipRule.NONE, Map.of(1, new Signal(null)));

		assertFalse(result.success());
		assertEquals(
			"Created 1 of 3 vocabularies; 'Foo 2' failed: " + Signal.class.getName(),
			result.error());
	}

	@Test
	void excludesRolledBackEntityWhenCommitFails() throws Throwable {
		BatchRunner.TransactionBoundary boundary =
			new BatchRunner.TransactionBoundary() {

				@Override
				public <T> T run(Callable<T> callable) throws Exception {
					T entity = callable.call();

					if (++_transactions == 2) {
						throw new Exception("commit failed");
					}

					return entity;
				}

			};

		BatchResult<String> result = _run(3, SkipRule.NONE, Map.of(), boundary);

		assertFalse(result.success());
		assertEquals(1, result.count());
		assertEquals(3, result.requested());
		assertEquals(0, result.skipped());
		assertEquals(List.of("Foo 1"), result.items());
		assertEquals(
			"Created 1 of 3 vocabularies; 'Foo 2' failed: commit failed",
			result.error());
		assertEquals(List.of("1/3"), _progress);
		assertEquals(List.of(0, 1), _indexes);
	}

	@Test
	void firstFailureReturnsNoItems() throws Throwable {
		BatchResult<String> result = _run(
			3, SkipRule.NONE, Map.of(0, new Exception("boom")));

		assertFalse(result.success());
		assertEquals(0, result.count());
		assertTrue(result.items().isEmpty());
		assertEquals(List.of(0), _indexes);
		assertTrue(_progress.isEmpty());
	}

	@Test
	void skipsDuplicateAndReportsProgressForEveryAttempt() throws Throwable {
		BatchResult<String> result = _run(
			3, SkipRule.of(IllegalArgumentException.class),
			Map.of(1, new IllegalArgumentException("duplicate")));

		assertFalse(result.success());
		assertEquals(2, result.count());
		assertEquals(3, result.requested());
		assertEquals(1, result.skipped());
		assertEquals(List.of("Foo 1", "Foo 3"), result.items());
		assertEquals(
			"Created 2 of 3 vocabularies; 1 skipped " +
				"(last: 'Foo 2' IllegalArgumentException: duplicate).",
			result.error());
		assertEquals(List.of("1/3", "2/3", "3/3"), _progress);
	}

	@Test
	void logsOriginalSkippedThrowableAndDescription() throws Throwable {
		Signal signal = new Signal("duplicate");

		try (CapturedLog log = new CapturedLog(BatchRunner.class, Level.WARN)) {
			_run(2, SkipRule.of(Signal.class), Map.of(1, signal));

			assertEquals(1, log.events().size());

			LogEvent event = log.events().get(0);

			assertEquals(Level.WARN, event.getLevel());
			assertAll(
				() -> assertSame(signal, event.getThrown()),
				() -> assertEquals(
					"vocabularies skipped: 'Foo 2' Signal: duplicate",
					event.getMessage().getFormattedMessage()));
		}
	}

	@Test
	void skipsWithNullMessage() throws Throwable {
		_assertSkip(new Signal(null), "'Foo 1' Signal");
	}

	@Test
	void skipsWithBlankMessage() throws Throwable {
		_assertSkip(new Signal("  "), "'Foo 1' Signal");
	}

	@Test
	void skipsWithAnonymousException() throws Throwable {
		Exception failure = new Exception("duplicate") {
		};

		_assertSkip(
			failure, "'Foo 1' " + failure.getClass().getName() + ": duplicate");
	}

	@Test
	void reportsLastSkipReason() throws Throwable {
		BatchResult<String> result = _run(
			3, SkipRule.of(Exception.class),
			Map.of(0, new Exception("first"), 2, new Exception("last")));

		assertFalse(result.success());
		assertEquals(2, result.skipped());
		assertEquals(List.of("Foo 2"), result.items());
		assertEquals(
			"Created 1 of 3 vocabularies; 2 skipped " +
				"(last: 'Foo 3' Exception: last).",
			result.error());
	}

	@Test
	void stopPreservesEarlierSkipCount() throws Throwable {
		BatchResult<String> result = _run(
			4, SkipRule.of(IllegalArgumentException.class),
			Map.of(
				1, new IllegalArgumentException("duplicate"),
				2, new IllegalStateException("boom")));

		assertFalse(result.success());
		assertEquals(1, result.skipped());
		assertEquals(List.of("Foo 1"), result.items());
		assertEquals(
			"Created 1 of 4 vocabularies; 'Foo 3' failed: boom", result.error());
		assertEquals(List.of(0, 1, 2), _indexes);
		assertEquals(List.of("1/4", "2/4"), _progress);
	}

	@Test
	void skipRuleMatchesSubclassesButNotUnrelatedExceptions() {
		SkipRule rule = SkipRule.of(
			IllegalStateException.class, IllegalArgumentException.class);

		assertTrue(rule.isSkip(new NumberFormatException()));
		assertFalse(rule.isSkip(new Exception()));
	}

	@Test
	void propagatesErrorsEvenWhenSkippable() {
		AssertionError error = new AssertionError("fatal");

		assertSame(
			error,
			assertThrows(
				AssertionError.class,
				() -> _run(3, SkipRule.of(Error.class), Map.of(0, error))));
	}

	@Test
	void wrapsPlainThrowableForRollback() throws Throwable {
		Throwable raw = new Throwable("raw");
		List<Exception> captured = new ArrayList<>();

		BatchRunner.TransactionBoundary boundary =
			new BatchRunner.TransactionBoundary() {

				@Override
				public <T> T run(Callable<T> callable) throws Exception {
					try {
						return callable.call();
					}
					catch (Exception exception) {
						captured.add(exception);

						throw exception;
					}
				}

			};

		BatchResult<String> result = BatchRunner.run(
			new BatchSpec(1, "Foo"), NamingPolicy.DISPLAY, "vocabularies",
			SkipRule.NONE, (current, total) -> {},
			(name, index) -> {
				throw raw;
			},
			boundary);

		assertEquals(1, captured.size());
		assertSame(raw, captured.get(0).getCause());
		assertFalse(result.success());
		assertTrue(result.error().endsWith("failed: raw"));
	}

	@Test
	void usesExceptionClassWhenMessageIsMissing() throws Throwable {
		BatchResult<String> result = _run(
			2, SkipRule.NONE, Map.of(0, new IllegalStateException()));

		assertTrue(result.error().contains("IllegalStateException"));
		assertFalse(result.error().contains("null"));
	}

	@Test
	void propagatesProgressFailure() {
		RuntimeException failure = new RuntimeException("progress");

		assertSame(
			failure,
			assertThrows(
				RuntimeException.class,
				() -> BatchRunner.run(
					new BatchSpec(2, "Foo"), NamingPolicy.DISPLAY,
					"vocabularies", SkipRule.NONE,
					(current, total) -> {
						throw failure;
					},
					(name, index) -> name, _boundary)));
	}

	private void _assertSkip(Throwable failure, String description)
		throws Throwable {

		try (CapturedLog log = new CapturedLog(BatchRunner.class, Level.WARN)) {
			BatchResult<String> result = _run(
				1, SkipRule.of(Throwable.class), Map.of(0, failure));

			assertEquals(
				"Created 0 of 1 vocabularies; 1 skipped (last: " + description +
					").",
				result.error());
			assertEquals(1, log.events().size());

			LogEvent event = log.events().get(0);

			assertEquals(
				"vocabularies skipped: " + description,
				event.getMessage().getFormattedMessage());
			assertSame(failure, event.getThrown());
		}
	}

	private void _assertSuccess(NamingPolicy policy, List<String> names)
		throws Throwable {

		List<Object> created = new ArrayList<>();
		List<String> actualNames = new ArrayList<>();

		BatchResult<Object> result = BatchRunner.run(
			new BatchSpec(3, "Foo"), policy, "vocabularies", SkipRule.NONE,
			(current, total) -> _progress.add(current + "/" + total),
			(name, index) -> {
				actualNames.add(name);
				_indexes.add(index);

				Object entity = new Object();

				created.add(entity);

				return entity;
			},
			_boundary);

		assertTrue(result.success());
		assertEquals(3, result.requested());
		assertEquals(3, result.count());
		assertEquals(0, result.skipped());
		assertNull(result.error());
		assertEquals(created, result.items());
		assertEquals(names, actualNames);
		assertEquals(List.of(0, 1, 2), _indexes);
		assertEquals(3, _transactions);
		assertEquals(List.of("1/3", "2/3", "3/3"), _progress);
	}

	private BatchResult<String> _run(
			int count, SkipRule rule, Map<Integer, Throwable> failures)
		throws Throwable {

		return _run(count, rule, failures, _boundary);
	}

	private BatchResult<String> _run(
			int count, SkipRule rule, Map<Integer, Throwable> failures,
			BatchRunner.TransactionBoundary boundary)
		throws Throwable {

		return BatchRunner.run(
			new BatchSpec(count, "Foo"), NamingPolicy.DISPLAY, "vocabularies",
			rule, (current, total) -> _progress.add(current + "/" + total),
			(name, index) -> {
				_indexes.add(index);

				if (failures.containsKey(index)) {
					throw failures.get(index);
				}

				return name;
			},
			boundary);
	}

	private final List<Integer> _indexes = new ArrayList<>();
	private final List<String> _progress = new ArrayList<>();
	private int _transactions;

	private final BatchRunner.TransactionBoundary _boundary =
		new BatchRunner.TransactionBoundary() {

			@Override
			public <T> T run(Callable<T> callable) throws Throwable {
				_transactions++;

				return callable.call();
			}

		};

	private static class Signal extends Throwable {

		private Signal(String message) {
			super(message);
		}

	}

}
