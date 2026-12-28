package com.liferay.support.tools.service;

import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.support.tools.utils.BatchTransaction;
import com.liferay.support.tools.utils.ProgressCallback;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

public final class BatchRunner {

	public static <T> BatchResult<T> run(
			BatchSpec batchSpec, NamingPolicy namingPolicy, String entityLabel,
			SkipRule skipRule, ProgressCallback progress,
			EntityFactory<T> factory)
		throws Throwable {

		return run(
			batchSpec, namingPolicy, entityLabel, skipRule, progress, factory,
			BatchTransaction::run);
	}

	@FunctionalInterface
	public interface EntityFactory<T> {

		T create(String name, int index) throws Throwable;

	}

	@FunctionalInterface
	public interface SkipRule {

		SkipRule NONE = throwable -> false;

		@SafeVarargs
		static SkipRule of(Class<? extends Throwable>... types) {
			return throwable -> {
				for (Class<? extends Throwable> type : types) {
					if (type.isInstance(throwable)) {
						return true;
					}
				}

				return false;
			};
		}

		boolean isSkip(Throwable throwable);

	}

	@FunctionalInterface
	interface TransactionBoundary {

		<T> T run(Callable<T> callable) throws Throwable;

	}

	static <T> BatchResult<T> run(
			BatchSpec batchSpec, NamingPolicy namingPolicy, String entityLabel,
			SkipRule skipRule, ProgressCallback progress,
			EntityFactory<T> factory, TransactionBoundary transaction)
		throws Throwable {

		int count = batchSpec.count();
		List<T> items = new ArrayList<>(count);
		int skipped = 0;
		String lastSkip = null;

		for (int i = 0; i < count; i++) {
			int index = i;
			String name = namingPolicy.resolve(batchSpec.baseName(), index);

			try {
				items.add(
					transaction.run(() -> _create(factory, name, index)));
			}
			catch (Error error) {
				throw error;
			}
			catch (Throwable throwable) {
				if (throwable instanceof PlainThrowableException) {
					throwable = throwable.getCause();
				}

				if (!skipRule.isSkip(throwable)) {
					String message = throwable.getMessage();

					if ((message == null) || message.isBlank()) {
						message = throwable.getClass().getName();
					}

					String error =
						"Created " + items.size() + " of " + count + " " +
							entityLabel + "; '" + name + "' failed: " + message;

					_log.error(error, throwable);

					return BatchResult.failure(count, items, skipped, error);
				}

				skipped++;
				lastSkip = _describeSkip(name, throwable);

				_log.warn(entityLabel + " skipped: " + lastSkip, throwable);
			}

			progress.onProgress(index + 1, count);
		}

		if (skipped == 0) {
			return BatchResult.success(count, items, 0);
		}

		return BatchResult.failure(
			count, items, skipped,
			"Created " + items.size() + " of " + count + " " + entityLabel +
				"; " + skipped + " skipped (last: " + lastSkip + ").");
	}

	private BatchRunner() {
	}

	private static <T> T _create(
			EntityFactory<T> factory, String name, int index)
		throws Exception {

		try {
			return factory.create(name, index);
		}
		catch (Exception | Error e) {
			throw e;
		}
		catch (Throwable throwable) {
			// BatchTransaction rolls back on Exception.
			throw new PlainThrowableException(throwable);
		}
	}

	private static String _describeSkip(String name, Throwable throwable) {
		String type = throwable.getClass().getSimpleName();

		if (type.isEmpty()) {
			type = throwable.getClass().getName();
		}

		String description = "'" + name + "' " + type;
		String message = throwable.getMessage();

		if ((message == null) || message.isBlank()) {
			return description;
		}

		return description + ": " + message;
	}

	private static final Log _log = LogFactoryUtil.getLog(BatchRunner.class);

	private static final class PlainThrowableException extends Exception {

		private PlainThrowableException(Throwable throwable) {
			super(throwable.getMessage(), throwable);
		}

	}

}
