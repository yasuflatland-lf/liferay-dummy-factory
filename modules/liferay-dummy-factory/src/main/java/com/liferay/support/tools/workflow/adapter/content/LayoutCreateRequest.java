package com.liferay.support.tools.workflow.adapter.content;

import com.liferay.support.tools.service.BatchSpec;
import com.liferay.support.tools.workflow.WorkflowParameterValues;
import com.liferay.support.tools.workflow.spi.WorkflowExecutionContext;

record LayoutCreateRequest(
	long userId,
	BatchSpec batchSpec,
	long groupId,
	String type,
	boolean privateLayout,
	boolean hidden) {

	static LayoutCreateRequest from(
		WorkflowExecutionContext workflowExecutionContext,
		WorkflowParameterValues workflowParameterValues) {

		return new LayoutCreateRequest(
			workflowExecutionContext.userId(),
			workflowParameterValues.requireBatchInput(),
			workflowParameterValues.requirePositiveLong("groupId"),
			workflowParameterValues.optionalString("type", "portlet"),
			workflowParameterValues.optionalBoolean("privateLayout", false),
			workflowParameterValues.optionalBoolean("hidden", false));
	}

}
