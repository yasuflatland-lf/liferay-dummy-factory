package com.liferay.support.tools.workflow.adapter.content;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.liferay.blogs.model.BlogsEntry;
import com.liferay.support.tools.service.BatchResult;
import com.liferay.support.tools.service.BlogsBatchSpec;
import com.liferay.support.tools.service.BlogsCreator;
import com.liferay.support.tools.utils.ProgressCallback;
import com.liferay.support.tools.workflow.DefaultWorkflowFunction;
import com.liferay.support.tools.workflow.WorkflowFunctionFactory;
import com.liferay.support.tools.workflow.WorkflowFunctionParameter;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;
import com.liferay.support.tools.workflow.spi.WorkflowExecutionContext;
import com.liferay.support.tools.workflow.spi.WorkflowStepResult;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class BlogsCreateWorkflowOperationAdapterTest {

	@Test
	void descriptorRequiresContentWithoutDefault() {
		DefaultWorkflowFunction function =
			(DefaultWorkflowFunction)new WorkflowFunctionFactory().create(
				new BlogsCreateWorkflowOperationAdapter());

		WorkflowFunctionParameter content =
			function.descriptor().parameters().stream().filter(
				parameter -> parameter.name().equals("content")
			).findFirst().orElseThrow();

		assertTrue(content.required());
		assertNull(content.defaultValue());
	}

	@Test
	void rejectsMissingContentBeforeCallingCreator() {
		StubBlogsCreator creator = new StubBlogsCreator(Map.of());
		BlogsCreateWorkflowOperationAdapter adapter =
			new BlogsCreateWorkflowOperationAdapter(creator);

		IllegalArgumentException exception = assertThrows(
			IllegalArgumentException.class,
			() -> adapter.execute(
				new WorkflowExecutionContext(51L),
				Map.of("baseName", "Blog", "count", 1, "groupId", 801L)));

		assertEquals("content is required", exception.getMessage());
		assertEquals(0, creator._calls);
	}

	@Test
	void executeIgnoresUserIdParameter() throws Throwable {
		StubBlogsCreator blogsCreator = new StubBlogsCreator(
			Map.of("getEntryId", 701L, "getTitle", "Blog 1"));
		BlogsCreateWorkflowOperationAdapter adapter =
			new BlogsCreateWorkflowOperationAdapter(blogsCreator);

		adapter.execute(
			new WorkflowExecutionContext(51L),
			Map.of(
				"userId", 99L, "baseName", "Blog", "count", 1, "groupId", 801L,
				"content", "body"));

		assertEquals(
			51L, blogsCreator._userId, "Creator must receive the context userId");
	}

	@Test
	void executeKeepsItemFieldOrderAndValues() throws Throwable {
		BlogsCreateWorkflowOperationAdapter adapter =
			new BlogsCreateWorkflowOperationAdapter(
				new StubBlogsCreator(
					Map.of("getEntryId", 701L, "getTitle", "Blog 1")));

		WorkflowStepResult result = adapter.execute(
			new WorkflowExecutionContext(51L),
			Map.of(
				"baseName", "Blog", "count", 1, "groupId", 801L,
				"content", "body"));

		Map<String, Object> item = result.items().get(0);

		assertEquals(List.of("entryId", "title"), List.copyOf(item.keySet()));
		assertEquals(Map.of("entryId", 701L, "title", "Blog 1"), item);
	}

	@Test
	void executeKeepsNullTitle() throws Throwable {
		BlogsCreateWorkflowOperationAdapter adapter =
			new BlogsCreateWorkflowOperationAdapter(
				new StubBlogsCreator(Map.of("getEntryId", 701L)));

		WorkflowStepResult result = adapter.execute(
			new WorkflowExecutionContext(51L),
			Map.of(
				"baseName", "Blog", "count", 1, "groupId", 801L,
				"content", "body"));
		Map<String, Object> item = result.items().get(0);

		assertTrue(item.containsKey("title"));
		assertNull(item.get("title"));
	}

	private static class StubBlogsCreator extends BlogsCreator {

		private StubBlogsCreator(Map<String, Object> values) {
			_values = values;
		}

		@Override
		public BatchResult<BlogsEntry> create(
			long userId, BlogsBatchSpec spec, ProgressCallback progress) {

			_calls++;
			_userId = userId;

			return BatchResult.success(
				spec.batch().count(),
				List.of(TestModelProxyUtil.proxy(BlogsEntry.class, _values)), 0);
		}

		private int _calls;
		private long _userId;
		private final Map<String, Object> _values;

	}

}
