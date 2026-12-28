package com.liferay.support.tools.workflow.adapter.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.liferay.support.tools.service.BatchResult;
import com.liferay.support.tools.service.BatchSpec;
import com.liferay.support.tools.service.SiteMembershipType;
import com.liferay.support.tools.service.usecase.SiteCreateUseCase;
import com.liferay.support.tools.service.usecase.SiteItemResult;
import com.liferay.support.tools.utils.ProgressCallback;
import com.liferay.support.tools.workflow.spi.WorkflowExecutionContext;
import com.liferay.support.tools.workflow.spi.WorkflowStepResult;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class SiteCreateWorkflowOperationAdapterTest {

	@Test
	void executeMapsInheritContentAndParentGroupId() throws Throwable {
		SiteItemResult item = new SiteItemResult(
			201L, "childsite 1", true, 100L, null, null);
		SiteCreateWorkflowOperationAdapter adapter =
			new SiteCreateWorkflowOperationAdapter(
				new _StubSiteCreateUseCase(
					BatchResult.success(1, List.of(item), 0)));

		WorkflowStepResult result = adapter.execute(
			new WorkflowExecutionContext(1L),
			Map.of(
				"count", 1,
				"baseName", "childsite",
				"parentGroupId", 100L,
				"inheritContent", true));

		assertTrue(result.success());
		assertEquals(1, result.count());
		assertEquals(
			List.of(
				Map.of(
					"groupId", 201L,
					"name", "childsite 1",
					"inheritContent", true,
					"parentGroupId", 100L)),
			result.items());
		assertEquals("site.create", adapter.operationName());
	}

	@Test
	void executeMapsLayoutSetPrototypeUuids() throws Throwable {
		SiteItemResult item = new SiteItemResult(
			201L, "protosite 1", false, 0L,
			"pub-uuid-1", "priv-uuid-1");
		SiteCreateWorkflowOperationAdapter adapter =
			new SiteCreateWorkflowOperationAdapter(
				new _StubSiteCreateUseCase(
					BatchResult.success(1, List.of(item), 0)));

		WorkflowStepResult result = adapter.execute(
			new WorkflowExecutionContext(1L),
			Map.of(
				"count", 1,
				"baseName", "protosite",
				"publicLayoutSetPrototypeId", 301L,
				"privateLayoutSetPrototypeId", 302L));

		assertTrue(result.success());
		assertEquals(
			List.of(
				Map.of(
					"groupId", 201L,
					"name", "protosite 1",
					"inheritContent", false,
					"parentGroupId", 0L,
					"publicLayoutSetPrototypeUuid", "pub-uuid-1",
					"privateLayoutSetPrototypeUuid", "priv-uuid-1")),
			result.items());
	}

	@Test
	void executePreservesSkippedSites() throws Throwable {
		String error =
			"Created 1 of 2 sites; 1 skipped " +
			"(last: 'testsite 2' DuplicateGroupException: duplicate).";
		SiteItemResult item = new SiteItemResult(
			201L, "testsite 1", false, 0L, null, null);
		SiteCreateWorkflowOperationAdapter adapter =
			new SiteCreateWorkflowOperationAdapter(
				new _StubSiteCreateUseCase(
					BatchResult.failure(2, List.of(item), 1, error)));

		WorkflowStepResult result = adapter.execute(
			new WorkflowExecutionContext(1L),
			Map.of("count", 2, "baseName", "testsite"));

		assertFalse(result.success());
		assertEquals(2, result.requested());
		assertEquals(1, result.count());
		assertEquals(1, result.skipped());
		assertEquals(error, result.error());
	}

	@Test
	void executePreservesStoppedBatch() throws Throwable {
		String error = "Created 1 of 3 sites; 'testsite 2' failed: boom";
		SiteItemResult item = new SiteItemResult(
			201L, "testsite 1", false, 0L, null, null);
		_StubSiteCreateUseCase siteCreateUseCase = new _StubSiteCreateUseCase(
			BatchResult.failure(3, List.of(item), 0, error));
		SiteCreateWorkflowOperationAdapter adapter =
			new SiteCreateWorkflowOperationAdapter(siteCreateUseCase);

		WorkflowStepResult result = adapter.execute(
			new WorkflowExecutionContext(1L),
			Map.of("count", 3, "baseName", "testsite"));

		assertFalse(result.success());
		assertEquals(3, result.requested());
		assertEquals(1, result.count());
		assertEquals(0, result.skipped());
		assertEquals(error, result.error());
		assertEquals(3, siteCreateUseCase._batchSpec.count());
		assertEquals("testsite", siteCreateUseCase._batchSpec.baseName());
	}

	private static class _StubSiteCreateUseCase extends SiteCreateUseCase {

		@Override
		public BatchResult<SiteItemResult> create(
			long userId, long companyId, BatchSpec batchSpec,
			SiteMembershipType membershipType, long parentGroupId,
			long siteTemplateId, boolean manualMembership,
			boolean inheritContent, boolean active, String description,
			long publicLayoutSetPrototypeId, long privateLayoutSetPrototypeId,
			ProgressCallback progress) {

			_batchSpec = batchSpec;

			return _result;
		}

		private _StubSiteCreateUseCase(BatchResult<SiteItemResult> result) {
			_result = result;
		}

		private BatchSpec _batchSpec;
		private final BatchResult<SiteItemResult> _result;

	}

}
