package com.liferay.support.tools.utils;

import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.transaction.Propagation;
import com.liferay.portal.kernel.transaction.TransactionCallbackUtil;
import com.liferay.portal.kernel.transaction.TransactionConfig;
import com.liferay.portal.kernel.transaction.TransactionInvokerUtil;

import java.util.concurrent.Callable;

/**
 * Static helper that wraps {@link TransactionInvokerUtil#invoke} with the
 * single transaction configuration used by every Creator in this module
 * ({@code Propagation.REQUIRED} + rollback on {@code Exception.class}).
 *
 * BatchRunner calls {@link #run(Callable)} once per entity by default.
 * CompanyCreator and UserCreator call it directly in their transaction
 * boundaries. WebContentCreator calls it directly in its own loop.
 */
public final class BatchTransaction {

	public static <T> T run(Callable<T> callable) throws Throwable {
		class Result {

			private boolean _committed;
			private T _value;

		}

		Result result = new Result();

		try {
			return TransactionInvokerUtil.invoke(
				_CONFIG,
				() -> {
					result._value = callable.call();

					TransactionCallbackUtil.registerCommitCallback(
						() -> {
							result._committed = true;

							return null;
						});

					return result._value;
				});
		}
		catch (Error error) {
			throw error;
		}
		catch (Throwable throwable) {
			if (!result._committed) {
				throw throwable;
			}

			// A listener failure after commit does not undo the entity.
			_log.error("Transaction listener failed after commit", throwable);

			return result._value;
		}
	}

	private BatchTransaction() {
	}

	private static final TransactionConfig _CONFIG =
		TransactionConfig.Factory.create(
			Propagation.REQUIRED, new Class<?>[] {Exception.class});

	private static final Log _log = LogFactoryUtil.getLog(
		BatchTransaction.class);

}
