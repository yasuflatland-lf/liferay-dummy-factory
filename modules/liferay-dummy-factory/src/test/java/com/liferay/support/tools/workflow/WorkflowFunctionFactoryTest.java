package com.liferay.support.tools.workflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.liferay.support.tools.service.BatchResult;
import com.liferay.support.tools.workflow.adapter.core.WorkflowResultNormalizer;
import com.liferay.support.tools.workflow.spi.WorkflowExecutionContext;
import com.liferay.support.tools.workflow.spi.WorkflowOperationAdapter;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class WorkflowFunctionFactoryTest {

	@ParameterizedTest
	@MethodSource(
		"com.liferay.support.tools.service.BatchResultContractCases#accepted")
	void createPreservesAcceptedBatchResults(
			boolean success, int count, int requested, int skipped, String error)
		throws Exception {

		BatchResult<String> batch = new BatchResult<>(
			success, count, requested, skipped, List.of("item"), error);
		WorkflowOperationAdapter adapter = new WorkflowOperationAdapter() {

			@Override
			public com.liferay.support.tools.workflow.spi.WorkflowStepResult execute(
				WorkflowExecutionContext context, Map<String, Object> parameters) {

				return WorkflowResultNormalizer.normalize(
					batch, item -> Map.of("name", item));
			}

			@Override
			public String operationName() {
				return "custom.batch";
			}
		};

		WorkflowFunction function = new WorkflowFunctionFactory().create(adapter);
		WorkflowStepResult result = function.executor().execute(
			new WorkflowStepExecutionRequest(
				"w-1", "s-1", adapter.operationName(), "idem-1", Map.of(),
				new DefaultWorkflowExecutionContext(Map.of(), 1001L, 2002L)));

		assertEquals(success, result.success());
		assertEquals(count, result.count());
		assertEquals(requested, result.requested());
		assertEquals(skipped, result.skipped());
		assertEquals(List.of(Map.of("name", "item")), result.items());
		assertEquals(success ? null : error, result.error());
	}

	@Test
	void createPreservesPerSiteItemsWithTotalArticleCount() throws Exception {
		List<Map<String, Object>> items = List.of(
			Map.of("groupId", 201L, "siteName", "Site", "created", 3, "failed", 0));
		WorkflowOperationAdapter adapter = new WorkflowOperationAdapter() {

			@Override
			public com.liferay.support.tools.workflow.spi.WorkflowStepResult execute(
				WorkflowExecutionContext workflowExecutionContext,
				Map<String, Object> parameters) {

				return new com.liferay.support.tools.workflow.spi.WorkflowStepResult(
					true, 3, 3, 0, items, null);
			}

			@Override
			public String operationName() {
				return "webContent.create";
			}
		};

		WorkflowFunction workflowFunction = new WorkflowFunctionFactory().create(
			adapter);
		WorkflowStepResult result = workflowFunction.executor().execute(
			new WorkflowStepExecutionRequest(
				"w-1", "s-1", "webContent.create", "idem-1",
				Map.of(
					"count", 3, "baseName", "Article", "baseArticle", "body",
					"groupIds", List.of(201L)),
				new DefaultWorkflowExecutionContext(Map.of(), 1001L, 2002L)));

		assertTrue(result.success());
		assertEquals(3, result.requested());
		assertEquals(3, result.count());
		assertEquals(0, result.skipped());
		assertEquals(1, result.items().size());
		assertEquals(items, result.items());
		assertNull(result.error());
	}

	@Test
	void createSupportsUnknownSpiOperationWithGenericDescriptor()
		throws Exception {

		WorkflowOperationAdapter adapter = new WorkflowOperationAdapter() {

			@Override
			public com.liferay.support.tools.workflow.spi.WorkflowStepResult execute(
				WorkflowExecutionContext workflowExecutionContext,
				Map<String, Object> parameters) {

				return new com.liferay.support.tools.workflow.spi.WorkflowStepResult(
					true, 1, 1, 0, List.of(Map.of("ok", true)), null);
			}

			@Override
			public String operationName() {
				return "custom.dynamic.operation";
			}
		};

		WorkflowFunction workflowFunction = new WorkflowFunctionFactory().create(
			adapter);

		assertEquals("custom.dynamic.operation", workflowFunction.operation());
		assertNotNull(workflowFunction.executor());
		assertNotNull(
			((DefaultWorkflowFunction)workflowFunction).descriptor());

		WorkflowStepResult result = workflowFunction.executor().execute(
			new WorkflowStepExecutionRequest(
				"w-1", "s-1", "custom.dynamic.operation", "idem-1", Map.of(),
				new DefaultWorkflowExecutionContext(
					Map.of(), 1001L, 2002L)));

		assertEquals(true, result.success());
		assertEquals(1, result.count());
	}

	@Test
	void createUsesExecutionContextIdentityInsteadOfInputOverrides()
		throws Exception {

		AtomicReference<WorkflowExecutionContext> capturedContext =
			new AtomicReference<>();

		WorkflowOperationAdapter adapter = new WorkflowOperationAdapter() {

			@Override
			public com.liferay.support.tools.workflow.spi.WorkflowStepResult execute(
				WorkflowExecutionContext workflowExecutionContext,
				Map<String, Object> parameters) {

				capturedContext.set(workflowExecutionContext);

				return new com.liferay.support.tools.workflow.spi.WorkflowStepResult(
					true, 1, 1, 0, List.of(Map.of("ok", true)), null);
			}

			@Override
			public String operationName() {
				return "custom.identity.operation";
			}
		};

		WorkflowFunction workflowFunction = new WorkflowFunctionFactory().create(
			adapter);

		workflowFunction.executor().execute(
			new WorkflowStepExecutionRequest(
				"w-1", "s-1", "custom.identity.operation", "idem-1",
				Map.of("userId", 999L, "companyId", 888L),
				new DefaultWorkflowExecutionContext(
					Map.of("userId", 999L, "companyId", 888L), 1001L, 2002L)));

		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class,
			() -> workflowFunction.executor().execute(
				new WorkflowStepExecutionRequest(
					"w-1", "s-2", "custom.identity.operation", "idem-2",
					Map.of("userId", 999L, "companyId", 888L),
					new DefaultWorkflowExecutionContext(Map.of(), 0L, 2002L))));

		assertEquals("userId is required", exception.getMessage());
		assertEquals(1001L, capturedContext.get().userId());
		assertEquals(2002L, capturedContext.get().companyId());
		assertTrue(capturedContext.get().userId() != 999L);
		assertTrue(capturedContext.get().companyId() != 888L);
	}

	@Test
	void createPreservesAdapterStepData() throws Exception {
		WorkflowOperationAdapter adapter = new WorkflowOperationAdapter() {

			@Override
			public com.liferay.support.tools.workflow.spi.WorkflowStepResult execute(
				WorkflowExecutionContext workflowExecutionContext,
				Map<String, Object> parameters) {

				return new com.liferay.support.tools.workflow.spi.WorkflowStepResult(
					true, 1, 1, 0, List.of(Map.of("ok", true)), null,
					Map.of("slug", "demo-site"));
			}

			@Override
			public String operationName() {
				return "custom.data.operation";
			}
		};

		WorkflowFunction workflowFunction = new WorkflowFunctionFactory().create(
			adapter);

		WorkflowStepResult result = workflowFunction.executor().execute(
			new WorkflowStepExecutionRequest(
				"w-1", "s-1", "custom.data.operation", "idem-1", Map.of(),
				new DefaultWorkflowExecutionContext(Map.of(), 1001L, 2002L)));

		assertEquals("demo-site", result.data().get("slug"));
	}

	@Test
	void executorPropagatesAdapterError() {
		AssertionError error = new AssertionError("adapter failed");

		assertSame(
			error,
			assertThrows(AssertionError.class, () -> _executeFailingAdapter(error)));
	}

	@Test
	void executorWrapsPlainThrowableWithCause() {
		Throwable failure = new Throwable("adapter failed");

		Exception exception = assertThrows(
			Exception.class, () -> _executeFailingAdapter(failure));

		assertSame(failure, exception.getCause());
	}

	private static void _executeFailingAdapter(Throwable failure)
		throws Exception {

		WorkflowOperationAdapter adapter = new WorkflowOperationAdapter() {

			@Override
			public com.liferay.support.tools.workflow.spi.WorkflowStepResult execute(
					WorkflowExecutionContext context, Map<String, Object> parameters)
				throws Throwable {

				throw failure;
			}

			@Override
			public String operationName() {
				return "custom.failure";
			}
		};

		WorkflowFunction function = new WorkflowFunctionFactory().create(adapter);

		function.executor().execute(
			new WorkflowStepExecutionRequest(
				"w-1", "s-1", adapter.operationName(), "idem-1", Map.of(),
				new DefaultWorkflowExecutionContext(Map.of(), 1001L, 2002L)));
	}

}
