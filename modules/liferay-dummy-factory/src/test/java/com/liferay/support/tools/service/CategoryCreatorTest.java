package com.liferay.support.tools.service;

import static com.liferay.support.tools.service.CreatorTestSupport.AcceptingIds;
import static com.liferay.support.tools.service.CreatorTestSupport.inject;
import static com.liferay.support.tools.service.CreatorTestSupport.injectProxy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.liferay.asset.kernel.model.AssetCategory;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.portal.kernel.transaction.TransactionInvokerUtil;
import com.liferay.portal.kernel.util.LocaleThreadLocal;
import com.liferay.support.tools.utils.ProgressCallback;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CategoryCreatorTest {

	@BeforeEach
	void setUp() throws Exception {
		new TransactionInvokerUtil().setTransactionInvoker(
			new DirectTransactionInvoker());

		inject(_creator, "_companyScopedIds", new AcceptingIds());
	}

	@AfterEach
	void tearDown() {
		new TransactionInvokerUtil().setTransactionInvoker(null);
	}

	@Test
	void usesSiteDefaultLocaleForTitle() throws Throwable {
		injectProxy(
			_creator, "_portal",
			(proxy, method, args) -> {
				assertEquals("getSiteDefaultLocale", method.getName());
				assertEquals(20L, args[0]);

				return Locale.JAPAN;
			});
		injectProxy(
			_creator, "_assetCategoryLocalService",
			(proxy, method, args) -> {
				assertEquals("addCategory", method.getName());
				assertEquals(Map.of(Locale.JAPAN, "Base 1"), args[4]);

				return TestModelProxyUtil.proxy(AssetCategory.class, Map.of());
			});

		try (SafeCloseable ignored =
				LocaleThreadLocal.setDefaultLocaleWithSafeCloseable(Locale.US)) {

			BatchResult<AssetCategory> result = _creator.create(
				30L, 20L, 40L, new BatchSpec(1, "Base"), ProgressCallback.NOOP);

			assertTrue(result.success());
		}
	}

	private final CategoryCreator _creator = new CategoryCreator();

}
