package com.liferay.support.tools.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.service.UserLocalService;
import com.liferay.portal.kernel.transaction.TransactionConfig;
import com.liferay.portal.kernel.transaction.TransactionInvoker;
import com.liferay.portal.kernel.transaction.TransactionInvokerUtil;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UserCreatorTest {

	@BeforeEach
	void setUp() {
		new TransactionInvokerUtil().setTransactionInvoker(
			new TransactionInvoker() {

				@Override
				public <T> T invoke(
						TransactionConfig transactionConfig, Callable<T> callable)
					throws Throwable {

					return callable.call();
				}

			});
	}

	@AfterEach
	void tearDown() {
		new TransactionInvokerUtil().setTransactionInvoker(null);
	}

	@Test
	void nonFakerUsesLowercaseIdentifierForScreenNameAndEmail() throws Throwable {
		UserCreator creator = new UserCreator();
		List<Object[]> calls = new ArrayList<>();
		Field field = UserCreator.class.getDeclaredField("_userLocalService");

		field.setAccessible(true);
		field.set(
			creator,
			Proxy.newProxyInstance(
				UserLocalService.class.getClassLoader(),
				new Class<?>[] {UserLocalService.class},
				(proxy, method, args) -> {
					assertEquals("addUserWithWorkflow", method.getName());
					calls.add(args);

					return TestModelProxyUtil.proxy(
						User.class, Map.of("getUserId", (long)calls.size()));
				}));

		UserBatchSpec spec = new UserBatchSpec(
			new BatchSpec(2, "Foo"), EmailDomain.of("example.com"), "test",
			true, "", null, null, null, null, null, false, "en_US", false,
			0L, 0L, null);

		creator.create(30L, 10L, spec, (current, total) -> {});

		assertEquals(2, calls.size());

		for (int i = 0; i < calls.size(); i++) {
			Object[] args = calls.get(i);
			String number = String.valueOf(i + 1);

			assertEquals("foo-" + number, args[6]);
			assertEquals("foo-" + number + "@example.com", args[7]);
			assertEquals("Foo", args[9]);
			assertEquals(number, args[11]);
		}
	}

}
