export interface WorkflowValidationError {
	code: string;
	message: string;
	path: string;
}

export interface WorkflowOnErrorPolicy {
	policy?: 'FAIL_FAST';
}

export type WorkflowParameter =
	| {from?: never; name: string; value: unknown}
	| {from: string; name: string; value?: never};

export interface WorkflowStepInput {
	id: string;
	idempotencyKey: string;
	onError?: WorkflowOnErrorPolicy;
	operation: string;
	params?: WorkflowParameter[];
}

export interface WorkflowRequestPayload {
	input?: Record<string, unknown>;
	schemaVersion: string;
	steps: WorkflowStepInput[];
	workflowId?: string;
}

export interface WorkflowPlanResponse {
	errors: WorkflowValidationError[];
	plan?: Record<string, unknown> | null;
}

export interface WorkflowExecuteResponse {
	errors: WorkflowValidationError[];
	execution: {status: 'SUCCEEDED' | 'FAILED'; [key: string]: unknown} | null;
}
