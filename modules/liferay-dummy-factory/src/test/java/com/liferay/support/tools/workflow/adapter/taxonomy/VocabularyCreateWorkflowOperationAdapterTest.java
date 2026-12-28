package com.liferay.support.tools.workflow.adapter.taxonomy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.liferay.asset.kernel.model.AssetVocabulary;
import com.liferay.support.tools.service.BatchResult;
import com.liferay.support.tools.service.BatchSpec;
import com.liferay.support.tools.service.VocabularyCreator;
import com.liferay.support.tools.utils.ProgressCallback;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;
import com.liferay.support.tools.workflow.spi.WorkflowExecutionContext;
import com.liferay.support.tools.workflow.spi.WorkflowStepResult;
import com.liferay.support.tools.workflow.adapter.taxonomy.dto.VocabularyCreateRequest;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class VocabularyCreateWorkflowOperationAdapterTest {

	@Test
	void executeMapsCreatedVocabulariesIntoStepResult() throws Throwable {
		StubVocabularyCreator vocabularyCreator = new StubVocabularyCreator(
			BatchResult.success(
				2,
				List.of(
					_assetVocabulary(501L, 601L, "Vocabulary 1"),
					_assetVocabulary(502L, 601L, "Vocabulary 2")),
				0));

		VocabularyCreateWorkflowOperationAdapter adapter =
			new VocabularyCreateWorkflowOperationAdapter(vocabularyCreator);
		WorkflowStepResult result = adapter.execute(
			new WorkflowExecutionContext(41L),
			Map.of("count", 2, "baseName", "Vocabulary", "groupId", 601L));

		assertTrue(result.success());
		assertEquals(2, result.requested());
		assertEquals(2, result.count());
		assertEquals(0, result.skipped());
		assertNull(result.error());
		assertEquals(
			List.of(
				Map.of(
					"vocabularyId", 501L,
					"groupId", 601L,
					"name", "Vocabulary 1"),
				Map.of(
					"vocabularyId", 502L,
					"groupId", 601L,
					"name", "Vocabulary 2")),
			result.items());
		assertEquals(41L, vocabularyCreator.userId);
		assertEquals(601L, vocabularyCreator.groupId);
		assertEquals(2, vocabularyCreator.batchSpec.count());
		assertEquals(
			"Vocabulary", vocabularyCreator.batchSpec.baseName());
		assertSame(ProgressCallback.NOOP, vocabularyCreator.progressCallback);
	}

	@Test
	void executeIgnoresUserIdParameter() throws Throwable {
		StubVocabularyCreator vocabularyCreator = new StubVocabularyCreator(
			BatchResult.success(
				1,
				List.of(
					_assetVocabulary(501L, 601L, "Vocabulary 1")),
				0));

		VocabularyCreateWorkflowOperationAdapter adapter =
			new VocabularyCreateWorkflowOperationAdapter(vocabularyCreator);

		adapter.execute(
			new WorkflowExecutionContext(41L),
			Map.of(
				"userId", 99L,
				"count", 1,
				"baseName", "Vocabulary",
				"groupId", 601L));

		assertEquals(41L, vocabularyCreator.userId);
	}

	@Test
	void executePreservesStoppedBatch() throws Throwable {
		String error = "Created 1 of 2 vocabularies; 'Vocabulary 2' failed: boom";
		BatchResult<AssetVocabulary> batch = BatchResult.failure(
			2, List.of(_assetVocabulary(501L, 601L, "Vocabulary 1")),
			0, error);
		VocabularyCreateWorkflowOperationAdapter adapter =
			new VocabularyCreateWorkflowOperationAdapter(
				new StubVocabularyCreator(batch));

		WorkflowStepResult result = adapter.execute(
			new WorkflowExecutionContext(41L),
			Map.of("count", 2, "baseName", "Vocabulary", "groupId", 601L));

		assertFalse(result.success());
		assertEquals(2, result.requested());
		assertEquals(1, result.count());
		assertEquals(0, result.skipped());
		assertEquals(error, result.error());
	}

	@Test
	void requestRejectsInvalidGroupId() {
		assertThrows(
			IllegalArgumentException.class,
			() -> new VocabularyCreateRequest(
				41L, 0L, new BatchSpec(1, "Vocabulary")));
	}

	private static AssetVocabulary _assetVocabulary(
		long vocabularyId, long groupId, String name) {

		return TestModelProxyUtil.proxy(
			AssetVocabulary.class,
			Map.of(
				"getGroupId", groupId,
				"getName", name,
				"getVocabularyId", vocabularyId));
	}

	private static class StubVocabularyCreator extends VocabularyCreator {

		@Override
		public BatchResult<AssetVocabulary> create(
			long userId, long groupId, BatchSpec batchSpec,
			ProgressCallback progress) {

			this.batchSpec = batchSpec;
			this.groupId = groupId;
			this.progressCallback = progress;
			this.userId = userId;

			return _result;
		}

		private StubVocabularyCreator(BatchResult<AssetVocabulary> result) {
			_result = result;
		}

		private final BatchResult<AssetVocabulary> _result;
		private BatchSpec batchSpec;
		private long groupId;
		private ProgressCallback progressCallback;
		private long userId;

	}

}
