package com.liferay.support.tools.workflow.adapter.content;

import com.liferay.support.tools.service.AssetTagNames;
import com.liferay.support.tools.service.WebContentBatchSpec;
import com.liferay.support.tools.workflow.WorkflowParameterValues;
import com.liferay.support.tools.workflow.spi.WorkflowExecutionContext;

record WebContentCreateRequest(long userId, WebContentBatchSpec batchSpec) {

	static WebContentCreateRequest from(
		WorkflowExecutionContext workflowExecutionContext,
		WorkflowParameterValues workflowParameterValues) {

		return new WebContentCreateRequest(
			workflowExecutionContext.userId(),
			new WebContentBatchSpec(
				workflowParameterValues.requireBatchInput(),
				workflowParameterValues.requirePositiveLongArray("groupIds"),
				workflowParameterValues.optionalLong("folderId", 0L),
				workflowParameterValues.optionalStringArray("locales"),
				workflowParameterValues.optionalBoolean("neverExpire", true),
				workflowParameterValues.optionalBoolean("neverReview", true),
				workflowParameterValues.optionalInt("createContentsType", 0),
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
