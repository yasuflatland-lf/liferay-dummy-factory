package com.liferay.support.tools.utils;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.liferay.portal.kernel.transaction.TransactionInvokerUtil;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BatchTransactionTest {

	@BeforeEach
	void setUp() {
		new TransactionInvokerUtil().setTransactionInvoker(_invoker);
	}

	@AfterEach
	void tearDown() {
		new TransactionInvokerUtil().setTransactionInvoker(null);
	}

	@Test
	void returnsValueWhenListenerFailsAfterCommit() throws Throwable {
		Object value = new Object();

		assertSame(value, BatchTransaction.run(() -> value));
	}

	@Test
	void returnsNullWhenListenerFailsAfterCommit() throws Throwable {
		assertNull(BatchTransaction.run(() -> null));
	}

	@Test
	void rethrowsCommitFailureBeforeCommittedEvent() {
		_invoker.failBeforeCommit = true;

		assertSame(
			_failure,
			assertThrows(Exception.class, () -> BatchTransaction.run(() -> 1)));
	}

	@Test
	void rethrowsCallableFailure() {
		Exception failure = new Exception("creation failed");

		assertSame(
			failure,
			assertThrows(
				Exception.class,
				() -> BatchTransaction.run(
					() -> {
						throw failure;
					})));
	}

	@Test
	void rethrowsErrorEvenAfterCommit() {
		Error error = new AssertionError("listener error");

		new TransactionInvokerUtil().setTransactionInvoker(
			new LifecycleTransactionInvoker(1, error));

		assertSame(
			error,
			assertThrows(Error.class, () -> BatchTransaction.run(() -> 1)));
	}

	@Test
	void rethrowsJoinedFailureBeforeOuterCommit() throws Throwable {
		LifecycleTransactionInvoker outer = new LifecycleTransactionInvoker(
			0, null);

		_invoker.join = true;

		outer.invoke(
			null,
			() -> {
				assertSame(
					_failure,
					assertThrows(
						Exception.class, () -> BatchTransaction.run(() -> 1)));

				return null;
			});
	}

	private final Exception _failure = new Exception("transaction failed");
	private final LifecycleTransactionInvoker _invoker =
		new LifecycleTransactionInvoker(1, _failure);

}
