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
import com.liferay.support.tools.service.MBReplyBatchSpec;
import com.liferay.support.tools.service.MBReplyCreator;
import com.liferay.support.tools.utils.ProgressCallback;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;
import com.liferay.support.tools.workflow.spi.WorkflowExecutionContext;
import com.liferay.support.tools.workflow.spi.WorkflowStepResult;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class MBReplyCreateWorkflowOperationAdapterTest {

	@Test
	void executeMapsCreatedRepliesIntoStepResult() throws Throwable {
		StubMBReplyCreator mbReplyCreator = new StubMBReplyCreator(
			BatchResult.success(
				2,
				List.of(
					_mbReply(1301L, 1401L, 1501L, 1601L, "RE: reply 1", "Body 1"),
					_mbReply(1302L, 1401L, 1501L, 1601L, "RE: reply 2", "Body 2")),
				0));

		MBReplyCreateWorkflowOperationAdapter adapter =
			new MBReplyCreateWorkflowOperationAdapter(mbReplyCreator);

		WorkflowStepResult result = adapter.execute(
			new WorkflowExecutionContext(71L),
			Map.of("body", "reply body", "count", 2, "threadId", 1601L));

		assertEquals("mbReply.create", adapter.operationName());
		assertTrue(result.success());
		assertEquals(2, result.count());
		assertEquals(0, result.skipped());
		assertNull(result.error());
		assertEquals(
			List.of(
				Map.of(
					"body", "Body 1", "messageId", 1301L, "subject",
					"RE: reply 1"),
				Map.of(
					"body", "Body 2", "messageId", 1302L, "subject",
					"RE: reply 2")),
			result.items());
		assertEquals(71L, mbReplyCreator.userId);
		assertEquals(1601L, mbReplyCreator.spec.threadId());
		assertEquals(2, mbReplyCreator.spec.batch().count());
		assertEquals("reply body", mbReplyCreator.spec.body());
		assertEquals("html", mbReplyCreator.spec.format());
		assertSame(ProgressCallback.NOOP, mbReplyCreator.progressCallback);
		assertSame(AssetTagNames.EMPTY, mbReplyCreator.spec.tags());
	}

	@Test
	void executeIgnoresUserIdParameter() throws Throwable {
		StubMBReplyCreator mbReplyCreator = new StubMBReplyCreator(
			BatchResult.success(
				1,
				List.of(
					_mbReply(1301L, 1401L, 1501L, 1601L, "RE: reply 1", "Body 1")),
				0));

		MBReplyCreateWorkflowOperationAdapter adapter =
			new MBReplyCreateWorkflowOperationAdapter(mbReplyCreator);

		adapter.execute(
			new WorkflowExecutionContext(71L),
			Map.of(
				"body", "reply body", "count", 1, "threadId", 1601L, "userId",
				72L));

		assertEquals(71L, mbReplyCreator.userId);
	}

	@Test
	void requestRejectsInvalidCount() {
		assertThrows(
			IllegalArgumentException.class,
			() -> new MBReplyCreateRequest(
				71L, 1601L, 0, "reply body", "", false, "en_US"));
	}

	@Test
	void requestRejectsMissingBody() {
		assertThrows(
			IllegalArgumentException.class,
			() -> new MBReplyCreateRequest(
				71L, 1601L, 1, null, "", false, "en_US"));
	}

	@Test
	void executePreservesStoppedBatch() throws Throwable {
		String error = "Created 1 of 2 message board replies; " +
			"'reply 2' failed: boom";
		BatchResult<MBMessage> batch = BatchResult.failure(
			2,
			List.of(
				_mbReply(1301L, 1401L, 1501L, 1601L, "RE: reply 1", "Body 1")),
			0, error);
		MBReplyCreateWorkflowOperationAdapter adapter =
			new MBReplyCreateWorkflowOperationAdapter(
				new StubMBReplyCreator(batch));

		WorkflowStepResult result = adapter.execute(
			new WorkflowExecutionContext(71L),
			Map.of(
				"body", "reply body", "count", 2, "format", "markdown",
				"threadId", 1601L));

		assertFalse(result.success());
		assertEquals(2, result.requested());
		assertEquals(1, result.count());
		assertEquals(0, result.skipped());
		assertEquals(error, result.error());
	}

	@Test
	void executeHonorsFakerEnableAndLocale() throws Throwable {
		StubMBReplyCreator mbReplyCreator = new StubMBReplyCreator(
			BatchResult.success(
				1,
				List.of(
					_mbReply(1301L, 1401L, 1501L, 1601L, "RE: reply 1", "Body 1")),
				0));

		MBReplyCreateWorkflowOperationAdapter adapter =
			new MBReplyCreateWorkflowOperationAdapter(mbReplyCreator);

		adapter.execute(
			new WorkflowExecutionContext(71L),
			Map.of(
				"body", "reply body", "count", 1, "threadId", 1601L,
				"fakerEnable", true, "locale", "ja_JP"));

		assertTrue(mbReplyCreator.spec.fakerEnable());
		assertEquals("ja_JP", mbReplyCreator.spec.locale());
	}

	private static MBMessage _mbReply(
		long messageId, long groupId, long categoryId, long threadId,
		String subject, String body) {

		return TestModelProxyUtil.proxy(
			MBMessage.class,
			Map.of(
				"getBody", body,
				"getCategoryId", categoryId,
				"getGroupId", groupId,
				"getMessageId", messageId,
				"getSubject", subject,
				"getThreadId", threadId));
	}

	private static class StubMBReplyCreator extends MBReplyCreator {

		@Override
		public BatchResult<MBMessage> create(
				long userId, MBReplyBatchSpec spec, ProgressCallback progress)
			throws Throwable {

			this.spec = spec;
			this.progressCallback = progress;
			this.userId = userId;

			return _result;
		}

		private StubMBReplyCreator(BatchResult<MBMessage> result) {
			_result = result;
		}

		private MBReplyBatchSpec spec;
		private ProgressCallback progressCallback;
		private final BatchResult<MBMessage> _result;
		private long userId;

	}

}
