package com.liferay.support.tools.workflow.adapter.content;

import com.liferay.support.tools.service.BlogsBatchSpec;
import com.liferay.support.tools.workflow.WorkflowParameterValues;
import com.liferay.support.tools.workflow.spi.WorkflowExecutionContext;

record BlogsCreateRequest(long userId, BlogsBatchSpec batchSpec) {

	static BlogsCreateRequest from(
		WorkflowExecutionContext workflowExecutionContext,
		WorkflowParameterValues workflowParameterValues) {

		return new BlogsCreateRequest(
			workflowExecutionContext.userId(),
			new BlogsBatchSpec(
				workflowParameterValues.requireBatchInput(),
				workflowParameterValues.requirePositiveLong("groupId"),
				workflowParameterValues.optionalString("content", ""),
				workflowParameterValues.optionalString("subtitle", ""),
				workflowParameterValues.optionalString("description", ""),
				workflowParameterValues.optionalBoolean("allowPingbacks", false),
				workflowParameterValues.optionalBoolean(
					"allowTrackbacks", false),
				workflowParameterValues.optionalStringArray(
					"trackbackURLs")));
	}

}
