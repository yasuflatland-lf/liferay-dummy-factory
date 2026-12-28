package com.liferay.support.tools.service;

import com.liferay.dynamic.data.mapping.model.DDMForm;
import com.liferay.dynamic.data.mapping.model.DDMStructure;
import com.liferay.portal.kernel.transaction.TransactionConfig;
import com.liferay.portal.kernel.transaction.TransactionInvokerUtil;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;

import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

final class CreatorTestSupport {

	static void inject(Object target, String fieldName, Object value)
		throws ReflectiveOperationException {

		Field field = target.getClass().getDeclaredField(fieldName);

		field.setAccessible(true);
		field.set(target, value);
	}

	static void injectProxy(
			Object target, String fieldName, InvocationHandler handler)
		throws ReflectiveOperationException {

		Class<?> type = target.getClass().getDeclaredField(fieldName).getType();

		inject(
			target, fieldName,
			Proxy.newProxyInstance(
				type.getClassLoader(), new Class<?>[] {type}, handler));
	}

	static void recordTransactions(List<String> events) {
		new TransactionInvokerUtil().setTransactionInvoker(
			new DirectTransactionInvoker() {

				@Override
				public <T> T invoke(
						TransactionConfig config, Callable<T> callable)
					throws Throwable {

					events.add("begin");

					try {
						return super.invoke(config, callable);
					}
					finally {
						events.add("end");
					}
				}

			});
	}

	private CreatorTestSupport() {
	}

	static class AcceptingIds extends CompanyScopedIds {

		@Override
		public long companyId(long userId) {
			return 10L;
		}

		@Override
		public DDMStructure ddmStructure(
			long companyId, String parameter, long id) {

			return TestModelProxyUtil.proxy(
				DDMStructure.class,
				Map.of("getStructureId", id, "getDDMForm", new DDMForm()));
		}

		@Override
		public void ddmTemplate(long companyId, String parameter, long id) {
		}

		@Override
		public void dlFolder(
				long companyId, long groupId, String parameter, long id) {
		}

		@Override
		public void dlFolder(long companyId, String parameter, long id) {
		}

		@Override
		public void group(long companyId, String parameter, long id) {
		}

		@Override
		public void journalFolder(long companyId, String parameter, long id) {
		}

		@Override
		public void layoutSetPrototype(
				long companyId, String parameter, long id) {
		}

		@Override
		public void mbCategory(
				long companyId, long groupId, String parameter, long id) {
		}

		@Override
		public void mbCategory(long companyId, String parameter, long id) {
		}

		@Override
		public void organization(long companyId, String parameter, long id) {
		}

		@Override
		public void role(
			long companyId, String parameter, long id, RoleType expected) {
		}

		@Override
		public void thread(long companyId, String parameter, long id) {
		}

		@Override
		public void user(long companyId, String parameter, long id) {
		}

		@Override
		public void userGroup(long companyId, String parameter, long id) {
		}

		@Override
		public void vocabulary(long companyId, String parameter, long id) {
		}

	}

}
