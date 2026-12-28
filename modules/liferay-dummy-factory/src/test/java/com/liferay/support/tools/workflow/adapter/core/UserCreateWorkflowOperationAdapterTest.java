package com.liferay.support.tools.workflow.adapter.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.liferay.support.tools.service.BatchResult;
import com.liferay.support.tools.service.UserBatchSpec;
import com.liferay.support.tools.service.usecase.UserCreateUseCase;
import com.liferay.support.tools.service.usecase.UserItemResult;
import com.liferay.support.tools.utils.ProgressCallback;
import com.liferay.support.tools.workflow.spi.WorkflowExecutionContext;
import com.liferay.support.tools.workflow.spi.WorkflowStepResult;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class UserCreateWorkflowOperationAdapterTest {

	@Test
	void executeMapsGroupIdAndLayoutUuidsWhenPresent() throws Throwable {
		UserItemResult item = new UserItemResult(
			"testuser-1@liferay.com", "testuser-1", 101L,
			201L, "pub-uuid-1", "priv-uuid-1");
		UserCreateWorkflowOperationAdapter adapter =
			new UserCreateWorkflowOperationAdapter(
				new _StubUserCreateUseCase(
					BatchResult.success(1, List.of(item), 0)));

		WorkflowStepResult result = adapter.execute(
			new WorkflowExecutionContext(1L),
			Map.of(
				"count", 1,
				"baseName", "testuser",
				"generatePersonalSiteLayouts", true,
				"publicLayoutSetPrototypeId", 301L));

		assertTrue(result.success());
		assertEquals(1, result.count());
		assertEquals(
			List.of(
				Map.of(
					"emailAddress", "testuser-1@liferay.com",
					"screenName", "testuser-1",
					"userId", 101L,
					"groupId", 201L,
					"publicLayoutSetPrototypeUuid", "pub-uuid-1",
					"privateLayoutSetPrototypeUuid", "priv-uuid-1")),
			result.items());
		assertEquals("user.create", adapter.operationName());
	}

	@Test
	void executeOmitsGroupIdAndUuidsWhenNotGenerated() throws Throwable {
		UserItemResult item = new UserItemResult(
			"testuser-1@liferay.com", "testuser-1", 101L,
			0L, null, null);
		UserCreateWorkflowOperationAdapter adapter =
			new UserCreateWorkflowOperationAdapter(
				new _StubUserCreateUseCase(
					BatchResult.success(1, List.of(item), 0)));

		WorkflowStepResult result = adapter.execute(
			new WorkflowExecutionContext(1L),
			Map.of("count", 1, "baseName", "testuser"));

		assertTrue(result.success());
		assertEquals(
			List.of(
				Map.of(
					"emailAddress", "testuser-1@liferay.com",
					"screenName", "testuser-1",
					"userId", 101L)),
			result.items());
	}

	@Test
	void executePassesRoleAndTargetIdsUnchanged() throws Throwable {
		UserItemResult item = new UserItemResult(
			"testuser-1@liferay.com", "testuser-1", 101L, 0L, null, null);
		_StubUserCreateUseCase useCase = new _StubUserCreateUseCase(
			BatchResult.success(1, List.of(item), 0));
		UserCreateWorkflowOperationAdapter adapter =
			new UserCreateWorkflowOperationAdapter(useCase);

		WorkflowStepResult result = adapter.execute(
			new WorkflowExecutionContext(1L),
			Map.of(
				"count", 1, "baseName", "testuser",
				"organizationIds", List.of(12L, 11L),
				"roleIds", List.of(22L, 21L),
				"siteRoleIds", List.of(32L, 31L),
				"orgRoleIds", List.of(42L, 41L),
				"groupIds", List.of(52L, 51L)));

		assertTrue(result.success());
		assertArrayEquals(new long[] {12, 11}, useCase._spec.organizationIds());
		assertArrayEquals(new long[] {22, 21}, useCase._spec.roleIds());
		assertArrayEquals(new long[] {32, 31}, useCase._spec.siteRoleIds());
		assertArrayEquals(new long[] {42, 41}, useCase._spec.orgRoleIds());
		assertArrayEquals(new long[] {52, 51}, useCase._spec.groupIds());
	}

	@ParameterizedTest
	@CsvSource(
		delimiter = '|',
		value = {
			"2|1|Created 1 of 2 users; 1 skipped " +
				"(last: 'testuser-2' MustNotBeDuplicate: duplicate screen name).",
			"3|0|Created 1 of 3 users; 'testuser-2' failed: duplicate email"
		})
	void executePreservesSkippedAndStoppedResults(
			int requested, int skipped, String error)
		throws Throwable {

		UserItemResult item = new UserItemResult(
			"testuser-1@liferay.com", "testuser-1", 101L, 0L, null, null);
		UserCreateWorkflowOperationAdapter adapter =
			new UserCreateWorkflowOperationAdapter(
				new _StubUserCreateUseCase(
					BatchResult.failure(requested, List.of(item), skipped, error)));

		WorkflowStepResult result = adapter.execute(
			new WorkflowExecutionContext(1L),
			Map.of("count", requested, "baseName", "testuser"));

		assertFalse(result.success());
		assertEquals(requested, result.requested());
		assertEquals(1, result.count());
		assertEquals(skipped, result.skipped());
		assertEquals(error, result.error());
		assertEquals(1, result.items().size());
		assertEquals(101L, result.items().get(0).get("userId"));
	}

	private static class _StubUserCreateUseCase extends UserCreateUseCase {

		@Override
		public BatchResult<UserItemResult> create(
			long creatorUserId, long companyId, UserBatchSpec spec,
			ProgressCallback progress) {

			assertEquals(_result.requested(), spec.batch().count());
			_spec = spec;

			return _result;
		}

		private _StubUserCreateUseCase(BatchResult<UserItemResult> result) {
			_result = result;
		}

		private final BatchResult<UserItemResult> _result;
		private UserBatchSpec _spec;

	}

}
