package com.liferay.support.tools.utils;

import com.liferay.portal.kernel.transaction.Propagation;
import com.liferay.portal.kernel.transaction.TransactionAttribute;
import com.liferay.portal.kernel.transaction.TransactionCallbackUtil;
import com.liferay.portal.kernel.transaction.TransactionConfig;
import com.liferay.portal.kernel.transaction.TransactionInvoker;
import com.liferay.portal.kernel.transaction.TransactionLifecycleListener;
import com.liferay.portal.kernel.transaction.TransactionStatus;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

import java.util.Map;
import java.util.concurrent.Callable;

public class LifecycleTransactionInvoker implements TransactionInvoker {

	public LifecycleTransactionInvoker(int failAt, Throwable failure) {
		_failAt = failAt;
		_failure = failure;
	}

	@Override
	public <T> T invoke(TransactionConfig config, Callable<T> callable)
		throws Throwable {

		TransactionStatus status = TestModelProxyUtil.proxy(
			TransactionStatus.class, Map.of("isNewTransaction", !join));
		boolean fail = (++_calls == _failAt);

		_listener.created(_attribute, status);

		T value;

		try {
			value = callable.call();

			if (fail && failBeforeCommit) {
				throw _failure;
			}
		}
		catch (Throwable throwable) {
			_listener.rollbacked(_attribute, status, throwable);

			throw throwable;
		}

		_listener.committed(_attribute, status);

		if (fail) {
			throw _failure;
		}

		return value;
	}

	public boolean failBeforeCommit;
	boolean join;

	private final TransactionAttribute _attribute = TestModelProxyUtil.proxy(
		TransactionAttribute.class, Map.of("getPropagation", Propagation.REQUIRED));
	private int _calls;
	private final int _failAt;
	private final Throwable _failure;
	private final TransactionLifecycleListener _listener =
		TransactionCallbackUtil.TRANSACTION_LIFECYCLE_LISTENER;

}
