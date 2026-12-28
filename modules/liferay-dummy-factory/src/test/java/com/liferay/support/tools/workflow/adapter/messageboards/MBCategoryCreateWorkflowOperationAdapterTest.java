package com.liferay.support.tools.workflow.adapter.messageboards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.liferay.message.boards.model.MBCategory;
import com.liferay.support.tools.service.BatchResult;
import com.liferay.support.tools.service.BatchSpec;
import com.liferay.support.tools.service.MBCategoryCreator;
import com.liferay.support.tools.utils.ProgressCallback;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;
import com.liferay.support.tools.workflow.spi.WorkflowExecutionContext;
import com.liferay.support.tools.workflow.spi.WorkflowStepResult;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class MBCategoryCreateWorkflowOperationAdapterTest {

	@Test
	void executeMapsCreatedCategoriesIntoStepResult() throws Throwable {
		StubMBCategoryCreator mbCategoryCreator = new StubMBCategoryCreator(
			BatchResult.success(
				2,
				List.of(
					_mbCategory(701L, 801L, "MB Category 1"),
					_mbCategory(702L, 801L, "MB Category 2")),
				0));

		MBCategoryCreateWorkflowOperationAdapter adapter =
			new MBCategoryCreateWorkflowOperationAdapter(mbCategoryCreator);

		WorkflowStepResult result = adapter.execute(
			new WorkflowExecutionContext(51L),
			Map.of(
				"baseName", "MB Category", "count", 2, "description",
				"desc", "groupId", 801L));

		assertEquals(
			MBCategoryCreateWorkflowOperationAdapter.OPERATION,
			adapter.operationName());
		assertTrue(result.success());
		assertEquals(2, result.requested());
		assertEquals(2, result.count());
		assertEquals(0, result.skipped());
		assertNull(result.error());
		assertEquals(
			List.of(
				Map.of(
					"categoryId", 701L, "groupId", 801L, "name",
					"MB Category 1"),
				Map.of(
					"categoryId", 702L, "groupId", 801L, "name",
					"MB Category 2")),
			result.items());
		assertEquals(51L, mbCategoryCreator.userId);
		assertEquals(801L, mbCategoryCreator.groupId);
		assertEquals(2, mbCategoryCreator.batchSpec.count());
		assertEquals(
			"MB Category", mbCategoryCreator.batchSpec.baseName());
		assertEquals("desc", mbCategoryCreator.description);
		assertSame(ProgressCallback.NOOP, mbCategoryCreator.progressCallback);
	}

	@Test
	void executeIgnoresUserIdParameter() throws Throwable {
		StubMBCategoryCreator mbCategoryCreator = new StubMBCategoryCreator(
			BatchResult.success(
				1, List.of(_mbCategory(701L, 801L, "MB Category 1")), 0));

		MBCategoryCreateWorkflowOperationAdapter adapter =
			new MBCategoryCreateWorkflowOperationAdapter(mbCategoryCreator);
		adapter.execute(
			new WorkflowExecutionContext(51L),
			Map.of(
				"userId", 99L,
				"baseName", "MB Category", "count", 1, "description",
				"desc", "groupId", 801L));

		assertEquals(51L, mbCategoryCreator.userId);
	}

	@Test
	void requestRejectsMissingDescription() {
		assertThrows(
			IllegalArgumentException.class,
			() -> new MBCategoryCreateRequest(
				51L, 801L, new BatchSpec(1, "MB Category"), null));
	}

	@Test
	void executePreservesStoppedBatch() throws Throwable {
		String error = "Created 1 of 2 message board categories; " +
			"'MB Category 2' failed: boom";
		BatchResult<MBCategory> batch = BatchResult.failure(
			2, List.of(_mbCategory(701L, 801L, "MB Category 1")),
			0, error);
		MBCategoryCreateWorkflowOperationAdapter adapter =
			new MBCategoryCreateWorkflowOperationAdapter(
				new StubMBCategoryCreator(batch));

		WorkflowStepResult result = adapter.execute(
			new WorkflowExecutionContext(51L),
			Map.of(
				"baseName", "MB Category", "count", 2, "description",
				"desc", "groupId", 801L));

		assertFalse(result.success());
		assertEquals(2, result.requested());
		assertEquals(1, result.count());
		assertEquals(0, result.skipped());
		assertEquals(error, result.error());
	}

	private static MBCategory _mbCategory(
		long categoryId, long groupId, String name) {

		return TestModelProxyUtil.proxy(
			MBCategory.class,
			Map.of(
				"getCategoryId", categoryId,
				"getGroupId", groupId,
				"getName", name));
	}

	private static class StubMBCategoryCreator extends MBCategoryCreator {

		@Override
		public BatchResult<MBCategory> create(
			long userId, long groupId, BatchSpec batchSpec, String description,
			ProgressCallback progress) {

			this.batchSpec = batchSpec;
			this.description = description;
			this.groupId = groupId;
			this.progressCallback = progress;
			this.userId = userId;

			return _result;
		}

		private StubMBCategoryCreator(BatchResult<MBCategory> result) {
			_result = result;
		}

		private final BatchResult<MBCategory> _result;
		private BatchSpec batchSpec;
		private String description;
		private long groupId;
		private ProgressCallback progressCallback;
		private long userId;

	}

}
