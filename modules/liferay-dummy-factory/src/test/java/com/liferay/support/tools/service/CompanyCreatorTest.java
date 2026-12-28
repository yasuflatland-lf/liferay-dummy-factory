package com.liferay.support.tools.service;

import static com.liferay.support.tools.service.CreatorTestSupport.inject;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.model.Company;
import com.liferay.portal.kernel.service.CompanyLocalService;
import com.liferay.portal.kernel.service.ServiceContext;
import com.liferay.portal.kernel.service.ServiceContextThreadLocal;
import com.liferay.portal.kernel.transaction.TransactionConfig;
import com.liferay.portal.kernel.transaction.TransactionInvokerUtil;
import com.liferay.support.tools.utils.ProgressCallback;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;
import com.liferay.support.tools.workflow.adapter.core.CompanyCreateWorkflowOperationAdapter;
import com.liferay.support.tools.workflow.spi.WorkflowExecutionContext;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

@ExtendWith(ModelHintsExtension.class)
class CompanyCreatorTest {

	@BeforeEach
	void setUp() {
		new TransactionInvokerUtil().setTransactionInvoker(
			new DirectTransactionInvoker() {

				@Override
				public <T> T invoke(
						TransactionConfig transactionConfig, Callable<T> callable)
					throws Throwable {

					_transactions++;

					T result = super.invoke(transactionConfig, callable);

					// Simulate commit work after the transaction body returns.
					_commitContexts.add(
						ServiceContextThreadLocal.getServiceContext());

					return result;
				}

			});
	}

	@AfterEach
	void tearDown() {
		new TransactionInvokerUtil().setTransactionInvoker(null);
		ServiceContextThreadLocal.remove();
	}

	@ParameterizedTest
	@ValueSource(ints = {1, 2})
	void addCompanyUsesNumberedHostsAndIsolatedServiceContext(int count)
		throws Throwable {

		ServiceContext original = new ServiceContext();

		ServiceContextThreadLocal.pushServiceContext(original);

		List<ServiceContext> contexts = new ArrayList<>();
		CompanyCreator creator = new CompanyCreator(
			_companyLocalService(
				(proxy, method, args) -> {
					if (method.getName().equals("addCompany")) {
						int number = contexts.size() + 1;

						assertEquals(number + "-webid", args[1]);
						assertEquals(number + "-vhost.example.com", args[2]);
						assertEquals(number + "-mx.example.com", args[3]);

						contexts.add(ServiceContextThreadLocal.getServiceContext());

						return TestModelProxyUtil.proxy(
							Company.class,
							Map.of("getCompanyId", (long)contexts.size()));
					}

					throw new UnsupportedOperationException(method.getName());
				}));
		List<String> progress = new ArrayList<>();

		BatchResult<Company> result = creator.create(
			count, "webid", "vhost.example.com", "mx.example.com", 0, true,
			(current, total) -> progress.add(current + "/" + total));

		assertTrue(result.success());
		assertEquals(count, result.count());
		assertEquals(
			(count == 1) ? List.of("1/1") : List.of("1/2", "2/2"), progress);
		assertEquals(count, contexts.size());
		assertEquals(count, _commitContexts.size());

		for (int i = 0; i < count; i++) {
			ServiceContext context = contexts.get(i);

			assertNotNull(context);
			assertSame(context, _commitContexts.get(i));
			assertNotSame(original, context);
			assertNull(context.getRequest());
			assertNull(context.getResponse());
		}

		if (count == 2) {
			assertNotSame(contexts.get(0), contexts.get(1));
		}

		assertSame(original, ServiceContextThreadLocal.getServiceContext());
	}

	@ParameterizedTest
	@CsvSource({
		"0, webid, count must be greater than 0",
		"1001, webid, count must be less than or equal to 1000",
		"1, '', baseName is required"
	})
	void rejectsInvalidBatchBeforeAddCompany(
		int count, String webId, String message) {

		CompanyCreator creator = new CompanyCreator(
			_companyLocalService(
				(proxy, method, args) -> {
					throw new AssertionError("Unexpected call to " + method.getName());
				}));

		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class,
			() -> creator.create(
				count, webId, "vhost.example.com", "mx.example.com", 0, true,
				ProgressCallback.NOOP));

		assertEquals(message, exception.getMessage());
	}

	@Test
	void returnsFirstTwoCompaniesWhenThirdFails() throws Throwable {
		Company first = TestModelProxyUtil.proxy(Company.class, Map.of());
		Company second = TestModelProxyUtil.proxy(Company.class, Map.of());
		List<String> webIds = new ArrayList<>();
		CompanyCreator creator = new CompanyCreator(
			_companyLocalService(
				(proxy, method, args) -> {
					assertEquals("addCompany", method.getName());
					webIds.add((String)args[1]);

					if (webIds.size() == 3) {
						throw new PortalException("boom");
					}

					return (webIds.size() == 1) ? first : second;
				}));

		BatchResult<Company> result = creator.create(
			4, "webid", "vhost.example.com", "mx.example.com", 0, true,
			ProgressCallback.NOOP);

		assertFalse(result.success());
		assertEquals(2, result.count());
		assertEquals(4, result.requested());
		assertEquals(0, result.skipped());
		assertEquals(List.of(first, second), result.items());
		assertEquals(List.of("1-webid", "2-webid", "3-webid"), webIds);
		assertEquals(
			"Created 2 of 4 companies; '3-webid' failed: boom", result.error());
	}

	@Test
	void restoresOriginalServiceContextWhenAddCompanyFails() throws Throwable {
		ServiceContext original = new ServiceContext();

		ServiceContextThreadLocal.pushServiceContext(original);

		CompanyCreator creator = new CompanyCreator(
			_companyLocalService(
				(proxy, method, args) -> {
					if (method.getName().equals("addCompany")) {
						throw new PortalException("boom");
					}

					throw new UnsupportedOperationException(method.getName());
				}));

		BatchResult<Company> result = creator.create(
			2, "webid", "vhost.example.com", "mx.example.com", 0, true,
			ProgressCallback.NOOP);

		assertFalse(result.success());
		assertEquals(0, result.count());
		assertEquals(2, result.requested());
		assertEquals(0, result.skipped());
		assertTrue(result.items().isEmpty());
		assertEquals(
			"Created 0 of 2 companies; '1-webid' failed: boom", result.error());
		assertSame(original, ServiceContextThreadLocal.getServiceContext());
	}

	@ParameterizedTest
	@CsvSource({
		"webId, '   ', host, mx",
		"webId, ' acme', host, mx",
		"webId, 'acme ', host, mx",
		"webId, '\u3000acme', host, mx",
		"virtualHostname, acme, ' host', mx",
		"virtualHostname, acme, 'host ', mx",
		"virtualHostname, acme, 'host\u3000', mx",
		"mx, acme, host, ' mx'",
		"mx, acme, host, 'mx '",
		"mx, acme, host, '\u3000mx'"
	})
	void rejectsIdentifierWhitespace(
		String field, String webId, String virtualHostname, String mx) {

		CompanyCreator creator = _recordingCreator();

		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class,
			() -> creator.create(
				1, webId, virtualHostname, mx, 0, true, ProgressCallback.NOOP));

		assertEquals(
			field + " must not have leading or trailing whitespace",
			exception.getMessage());
		assertEquals(0, _transactions);
		assertTrue(_calls.isEmpty());
	}

	@Test
	void workflowRejectsUntrimmedWebId() throws Exception {
		CompanyCreateWorkflowOperationAdapter adapter =
			new CompanyCreateWorkflowOperationAdapter();

		inject(adapter, "_companyCreator", _recordingCreator());

		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class,
			() -> adapter.execute(
				new WorkflowExecutionContext(1L),
				Map.of(
					"count", 1, "webId", " acme ", "virtualHostname", "host",
					"mx", "mx")));

		assertEquals(
			"webId must not have leading or trailing whitespace",
			exception.getMessage());
		assertEquals(0, _transactions);
		assertTrue(_calls.isEmpty());
	}

	@ParameterizedTest
	@CsvSource({"0, 75", "1, 200", "2, 200"})
	void acceptsLongestIdentifierAtLimit(int index, int limit) throws Throwable {
		String[] values = {"acme", "host", "mx"};

		values[index] = "x".repeat(limit - 2);

		BatchResult<Company> result = _recordingCreator().create(
			9, values[0], values[1], values[2], 0, true, ProgressCallback.NOOP);

		assertTrue(result.success());
		assertEquals(9, result.count());
		assertEquals(9, _calls.size());
		assertEquals("9-" + values[index], _calls.get(8)[index + 1]);
	}

	@ParameterizedTest
	@CsvSource({"webId, 0, 75", "virtualHostname, 1, 200", "mx, 2, 200"})
	void rejectsLongestIdentifierOverLimit(String field, int index, int limit) {
		String[] values = {"acme", "host", "mx"};

		values[index] = "x".repeat(limit - 2);

		CompanyCreator creator = _recordingCreator();

		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class,
			() -> creator.create(
				10, values[0], values[1], values[2], 0, true,
				ProgressCallback.NOOP));

		assertEquals(
			field + " is too long: the longest generated value has " +
				(limit + 1) + " characters, the limit is " + limit,
			exception.getMessage());
		assertEquals(0, _transactions);
		assertTrue(_calls.isEmpty());
	}

	private CompanyCreator _recordingCreator() {
		return new CompanyCreator(
			_companyLocalService(
				(proxy, method, args) -> {
					assertEquals("addCompany", method.getName());
					_calls.add(args);

					return TestModelProxyUtil.proxy(
						Company.class,
						Map.of("getCompanyId", (long)_calls.size(), "getWebId", args[1]));
				}));
	}

	private CompanyLocalService _companyLocalService(
		InvocationHandler invocationHandler) {

		return (CompanyLocalService)Proxy.newProxyInstance(
			CompanyLocalService.class.getClassLoader(),
			new Class<?>[] {CompanyLocalService.class}, invocationHandler);
	}

	private final List<Object[]> _calls = new ArrayList<>();
	private final List<ServiceContext> _commitContexts = new ArrayList<>();
	private int _transactions;

}
