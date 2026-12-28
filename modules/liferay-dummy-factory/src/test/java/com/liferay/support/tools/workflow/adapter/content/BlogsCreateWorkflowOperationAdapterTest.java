package com.liferay.support.tools.workflow.adapter.content;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.liferay.blogs.model.BlogsEntry;
import com.liferay.support.tools.service.BatchResult;
import com.liferay.support.tools.service.BlogsBatchSpec;
import com.liferay.support.tools.service.BlogsCreator;
import com.liferay.support.tools.utils.ProgressCallback;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;
import com.liferay.support.tools.workflow.spi.WorkflowExecutionContext;
import com.liferay.support.tools.workflow.spi.WorkflowStepResult;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class BlogsCreateWorkflowOperationAdapterTest {

	@Test
	void executeIgnoresUserIdParameter() throws Throwable {
		StubBlogsCreator blogsCreator = new StubBlogsCreator(
			Map.of("getEntryId", 701L, "getTitle", "Blog 1"));
		BlogsCreateWorkflowOperationAdapter adapter =
			new BlogsCreateWorkflowOperationAdapter(blogsCreator);

		adapter.execute(
			new WorkflowExecutionContext(51L),
			Map.of("userId", 99L, "baseName", "Blog", "count", 1, "groupId", 801L));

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
			Map.of("baseName", "Blog", "count", 1, "groupId", 801L));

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
			Map.of("baseName", "Blog", "count", 1, "groupId", 801L));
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

			_userId = userId;

			return BatchResult.success(
				spec.batch().count(),
				List.of(TestModelProxyUtil.proxy(BlogsEntry.class, _values)), 0);
		}

		private long _userId;
		private final Map<String, Object> _values;

	}

}
