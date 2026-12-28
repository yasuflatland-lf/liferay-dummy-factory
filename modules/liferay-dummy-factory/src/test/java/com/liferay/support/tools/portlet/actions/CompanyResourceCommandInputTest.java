package com.liferay.support.tools.portlet.actions;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.model.ModelHints;
import com.liferay.portal.kernel.model.ModelHintsUtil;
import com.liferay.portal.kernel.service.CompanyLocalService;
import com.liferay.portal.kernel.transaction.TransactionConfig;
import com.liferay.portal.kernel.transaction.TransactionInvoker;
import com.liferay.portal.kernel.transaction.TransactionInvokerUtil;
import com.liferay.support.tools.service.CompanyCreator;
import com.liferay.support.tools.workflow.adapter.TestJsonObjects;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

import java.lang.reflect.Proxy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CompanyResourceCommandInputTest extends ResourceCommandTestSupport {

	@BeforeEach
	void setUp() {
		_previousHints = ModelHintsUtil.getModelHints();
		new ModelHintsUtil().setModelHints(
			TestModelProxyUtil.proxy(
				ModelHints.class, Map.of("getMaxLength", 75)));
		new TransactionInvokerUtil().setTransactionInvoker(
			new TransactionInvoker() {

				@Override
				public <T> T invoke(
						TransactionConfig config, Callable<T> callable)
					throws Throwable {

					return callable.call();
				}

			});
	}

	@AfterEach
	void tearDown() {
		new TransactionInvokerUtil().setTransactionInvoker(null);
		new ModelHintsUtil().setModelHints(_previousHints);
	}

	@ParameterizedTest
	@CsvSource({
		"webId,'   '", "webId,' acme '", "virtualHostname,' host '", "mx,' mx '"
	})
	void rejectsUntrimmedIdentifier(String field, String value)
		throws Exception {

		CompanyCreator creator = new CompanyCreator();
		List<String> calls = new ArrayList<>();

		inject(
			creator, "_companyLocalService",
			Proxy.newProxyInstance(
				CompanyLocalService.class.getClassLoader(),
				new Class<?>[] {CompanyLocalService.class},
				(proxy, method, args) -> {
					calls.add(method.getName());

					throw new AssertionError(
						"Unexpected call to " + method.getName());
				}));

		JSONObject data = TestJsonObjects.object();

		data.put("count", 1);
		data.put("webId", "acme");
		data.put("virtualHostname", "host");
		data.put("mx", "mx");
		data.put(field, value);

		assertRejected(
			new CompanyResourceCommand(), "_companyCreator", creator, data,
			field + " must not have leading or trailing whitespace");
		assertTrue(calls.isEmpty());
	}

	private ModelHints _previousHints;

}
