package com.liferay.support.tools.service;

import static com.liferay.support.tools.service.CreatorTestSupport.AcceptingIds;
import static com.liferay.support.tools.service.CreatorTestSupport.inject;
import static com.liferay.support.tools.service.CreatorTestSupport.injectProxy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.liferay.portal.kernel.model.Organization;
import com.liferay.portal.kernel.transaction.TransactionInvokerUtil;
import com.liferay.support.tools.utils.ProgressCallback;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class OrganizationCreatorTest {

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
	void failsWhenRequestedParentWasReplacedByRoot() throws Throwable {
		BatchResult<Organization> result = _create(5L, 0L);

		assertFalse(result.success());
		assertEquals(0, result.count());
		assertEquals(0, result.skipped());
		assertTrue(result.items().isEmpty());
		assertTrue(result.error().contains("parentOrganizationId 5"));
	}

	@ParameterizedTest
	@ValueSource(longs = {0L, 5L})
	void acceptsMatchingParent(long parentId) throws Throwable {
		BatchResult<Organization> result = _create(parentId, parentId);

		assertTrue(result.success());
		assertEquals(1, result.items().size());
		assertEquals(parentId, result.items().get(0).getParentOrganizationId());
	}

	private BatchResult<Organization> _create(long requested, long actual)
		throws Throwable {

		injectProxy(
			_creator, "_organizationLocalService",
			(proxy, method, args) -> {
				assertEquals("addOrganization", method.getName());
				assertEquals(requested, args[1]);

				return TestModelProxyUtil.proxy(
					Organization.class, Map.of("getParentOrganizationId", actual));
			});

		return _creator.create(
			1L, new BatchSpec(1, "Base"), requested, false,
			ProgressCallback.NOOP);
	}

	private final OrganizationCreator _creator = new OrganizationCreator();

}
