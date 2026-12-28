package com.liferay.support.tools.workflow.adapter.messageboards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.liferay.message.boards.model.MBMessage;
import com.liferay.support.tools.service.AssetTagNames;
import com.liferay.support.tools.service.BatchResult;
import com.liferay.support.tools.service.BatchSpec;
import com.liferay.support.tools.service.MBThreadBatchSpec;
import com.liferay.support.tools.service.MBThreadCreator;
import com.liferay.support.tools.utils.ProgressCallback;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;
import com.liferay.support.tools.workflow.spi.WorkflowExecutionContext;
import com.liferay.support.tools.workflow.spi.WorkflowStepResult;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class MBThreadCreateWorkflowOperationAdapterTest {

	@Test
	void executeMapsCreatedThreadsIntoStepResult() throws Throwable {
		StubMBThreadCreator mbThreadCreator = new StubMBThreadCreator(
			BatchResult.success(
				2,
				List.of(
					_mbMessage(901L, 1001L, 1101L, 1201L, "Thread 1"),
					_mbMessage(902L, 1001L, 1101L, 1202L, "Thread 2")),
				0));

		MBThreadCreateWorkflowOperationAdapter adapter =
			new MBThreadCreateWorkflowOperationAdapter(mbThreadCreator);

		WorkflowStepResult result = adapter.execute(
			new WorkflowExecutionContext(61L),
			Map.of(
				"baseName", "Thread", "body", "body", "categoryId", 1101L,
				"count", 2, "groupId", 1001L));

		assertEquals(
			MBThreadCreateWorkflowOperationAdapter.OPERATION,
			adapter.operationName());
		assertTrue(result.success());
		assertEquals(2, result.requested());
		assertEquals(2, result.count());
		assertEquals(0, result.skipped());
		assertNull(result.error());
		assertEquals(
			List.of(
				Map.of(
					"categoryId", 1101L, "groupId", 1001L, "messageId",
					901L, "subject", "Thread 1", "threadId", 1201L),
				Map.of(
					"categoryId", 1101L, "groupId", 1001L, "messageId",
					902L, "subject", "Thread 2", "threadId", 1202L)),
			result.items());
		assertEquals(61L, mbThreadCreator.userId);
		assertEquals(1001L, mbThreadCreator.groupId);
		assertEquals(1101L, mbThreadCreator.categoryId);
		assertEquals(2, mbThreadCreator.mbThreadBatchSpec.batch().count());
		assertEquals(
			"Thread", mbThreadCreator.mbThreadBatchSpec.batch().baseName());
		assertEquals("body", mbThreadCreator.body);
		assertEquals("html", mbThreadCreator.format);
		assertSame(ProgressCallback.NOOP, mbThreadCreator.progressCallback);
		assertSame(AssetTagNames.EMPTY, mbThreadCreator.mbThreadBatchSpec.tags());
	}

	@Test
	void executeIgnoresUserIdParameter() throws Throwable {
		StubMBThreadCreator mbThreadCreator = new StubMBThreadCreator(
			BatchResult.success(
				1,
				List.of(
					_mbMessage(901L, 1001L, 1101L, 1201L, "Thread 1")),
				0));

		MBThreadCreateWorkflowOperationAdapter adapter =
			new MBThreadCreateWorkflowOperationAdapter(mbThreadCreator);
		adapter.execute(
			new WorkflowExecutionContext(61L),
			Map.of(
				"userId", 99L,
				"baseName", "Thread", "body", "body", "categoryId", 1101L,
				"count", 1, "groupId", 1001L));

		assertEquals(61L, mbThreadCreator.userId);
	}

	@Test
	void requestRejectsNegativeCategoryId() {
		assertThrows(
			IllegalArgumentException.class,
			() -> new MBThreadCreateRequest(
				61L, 1001L, -1L, new BatchSpec(1, "Thread"), "body", ""));
	}

	@Test
	void requestRejectsMissingBody() {
		assertThrows(
			IllegalArgumentException.class,
			() -> new MBThreadCreateRequest(
				61L, 1001L, 1101L, new BatchSpec(1, "Thread"), null, ""));
	}

	@Test
	void executePreservesStoppedBatch() throws Throwable {
		String error = "Created 1 of 2 message board threads; " +
			"'Thread 2' failed: boom";
		BatchResult<MBMessage> batch = BatchResult.failure(
			2, List.of(_mbMessage(901L, 1001L, 1101L, 1201L, "Thread 1")),
			0, error);
		MBThreadCreateWorkflowOperationAdapter adapter =
			new MBThreadCreateWorkflowOperationAdapter(
				new StubMBThreadCreator(batch));

		WorkflowStepResult result = adapter.execute(
			new WorkflowExecutionContext(61L),
			Map.of(
				"baseName", "Thread", "body", "body", "categoryId", 1101L,
				"count", 2, "format", "markdown", "groupId", 1001L));

		assertFalse(result.success());
		assertEquals(2, result.requested());
		assertEquals(1, result.count());
		assertEquals(0, result.skipped());
		assertEquals(error, result.error());
	}

	private static MBMessage _mbMessage(
		long messageId, long groupId, long categoryId, long threadId,
		String subject) {

		return TestModelProxyUtil.proxy(
			MBMessage.class,
			Map.of(
				"getCategoryId", categoryId,
				"getGroupId", groupId,
				"getMessageId", messageId,
				"getSubject", subject,
				"getThreadId", threadId));
	}

	private static class StubMBThreadCreator extends MBThreadCreator {

		@Override
		public BatchResult<MBMessage> create(
				long userId, MBThreadBatchSpec spec, ProgressCallback progress)
			throws Throwable {

			this.mbThreadBatchSpec = spec;
			this.body = spec.body();
			this.categoryId = spec.categoryId();
			this.format = spec.format();
			this.groupId = spec.groupId();
			this.progressCallback = progress;
			this.userId = userId;

			return _result;
		}

		private StubMBThreadCreator(BatchResult<MBMessage> result) {
			_result = result;
		}

		private final BatchResult<MBMessage> _result;
		private MBThreadBatchSpec mbThreadBatchSpec;
		private String body;
		private long categoryId;
		private String format;
		private long groupId;
		private ProgressCallback progressCallback;
		private long userId;

	}

}
