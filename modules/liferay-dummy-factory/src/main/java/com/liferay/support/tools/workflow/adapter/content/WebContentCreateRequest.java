package com.liferay.support.tools.workflow.adapter.content;

import com.liferay.support.tools.service.AssetTagNames;
import com.liferay.support.tools.service.BatchSpec;
import com.liferay.support.tools.service.WebContentBatchSpec;
import com.liferay.support.tools.service.WebContentMode;
import com.liferay.support.tools.workflow.WorkflowParameterValues;
import com.liferay.support.tools.workflow.spi.WorkflowExecutionContext;

record WebContentCreateRequest(long userId, WebContentBatchSpec batchSpec) {

	static WebContentCreateRequest from(
		WorkflowExecutionContext workflowExecutionContext,
		WorkflowParameterValues workflowParameterValues) {

		BatchSpec batch = workflowParameterValues.requireBatchInput();
		long[] groupIds = workflowParameterValues.requirePositiveLongArray(
			"groupIds");

		return new WebContentCreateRequest(
			workflowExecutionContext.userId(),
			new WebContentBatchSpec(
				batch, groupIds,
				workflowParameterValues.optionalLong("folderId", 0L),
				workflowParameterValues.optionalStringArray("locales"),
				workflowParameterValues.optionalBoolean("neverExpire", true),
				workflowParameterValues.optionalBoolean("neverReview", true),
				WebContentMode.fromCode(
					workflowParameterValues.optionalInt("createContentsType", 0)),
				workflowParameterValues.optionalString("baseArticle", ""),
				workflowParameterValues.optionalInt("titleWords", 5),
				workflowParameterValues.optionalInt("totalParagraphs", 3),
				workflowParameterValues.optionalInt("randomAmount", 3),
				workflowParameterValues.optionalString("linkLists", ""),
				workflowParameterValues.optionalLong("ddmStructureId", 0L),
				workflowParameterValues.optionalLong("ddmTemplateId", 0L),
				AssetTagNames.EMPTY));
	}

}
