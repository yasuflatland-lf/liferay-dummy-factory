import {act, render, screen, fireEvent, waitFor} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import WorkflowJsonEditor from '../../../src/main/resources/META-INF/resources/js/components/WorkflowJsonEditor';
import type {WorkflowValidationError} from '../../../src/main/resources/META-INF/resources/js/types/workflow';
import {_resetSchemaForTest} from '../../../src/main/resources/META-INF/resources/js/utils/workflowJsonSchema';

function i18n(key: string): string {
	const text = Liferay.Language.get(key);

	expect(text).not.toBe(key);
	expect(text.length).toBeGreaterThan(0);

	return text;
}

function actionTitle(titleKey: string, actionKey: string): string {
	return i18n(titleKey).replace('{0}', i18n(actionKey));
}

const MINIMAL_WORKFLOW_JSON =
	'{"schemaVersion":"1.0","workflowId":"t","steps":[{"id":"a","operation":"noop","idempotencyKey":"x"}]}';

const defaultProps = {
	executeResourceURL: '/o/ldf-workflow/execute',
	onChange: () => undefined,
	planResourceURL: '/o/ldf-workflow/plan',
	value: '',
};

const succeededStep = {
	error: null,
	operation: 'noop',
	result: {
		count: 1,
		data: {},
		error: null,
		items: [{}],
		requested: 1,
		skipped: 0,
		success: true,
	},
	status: 'SUCCEEDED',
	stepId: 'a',
};

const VALID_SCHEMA = {
	$schema: 'https://json-schema.org/draft/2020-12/schema',
	additionalProperties: false,
	properties: {
		input: {type: 'object'},
		schemaVersion: {const: '1.0', type: 'string'},
		steps: {
			items: {
				additionalProperties: false,
				properties: {
					id: {type: 'string'},
					idempotencyKey: {type: 'string'},
					onError: {
						additionalProperties: false,
						properties: {
							policy: {enum: ['FAIL_FAST'], type: 'string'},
						},
						type: 'object',
					},
					operation: {type: 'string'},
					params: {
						items: {
							oneOf: [
								{
									additionalProperties: false,
									properties: {
										name: {type: 'string'},
										value: {},
									},
									required: ['name', 'value'],
									type: 'object',
								},
								{
									additionalProperties: false,
									properties: {
										from: {type: 'string'},
										name: {type: 'string'},
									},
									required: ['name', 'from'],
									type: 'object',
								},
							],
						},
						type: 'array',
					},
				},
				required: ['id', 'operation', 'idempotencyKey'],
				type: 'object',
			},
			minItems: 1,
			type: 'array',
		},
		workflowId: {type: 'string'},
	},
	required: ['schemaVersion', 'steps'],
	type: 'object',
};

function succeededExecutionResponse() {
	return Response.json({
		errors: [],
		execution: {
			failedStepId: null,
			status: 'SUCCEEDED',
			steps: [succeededStep],
			workflowId: 't',
		},
	});
}

function planResponse(errors: WorkflowValidationError[] = []) {
	return Response.json({
		errors,
		plan: {
			definition: {
				input: {},
				schemaVersion: '1.0',
				steps: [
					{
						id: 'a',
						idempotencyKey: 'x',
						onErrorPolicy: 'FAIL_FAST',
						operation: 'noop',
						parameters: [],
					},
				],
				workflowId: 't',
			},
		},
	});
}

function stubFetch(
	actionHandler: (url: string) => Response | Promise<Response>
) {
	vi.stubGlobal(
		'fetch',
		vi.fn(async (url: string) => {
			if (url === '/o/ldf-workflow/schema') {
				return Response.json({schema: VALID_SCHEMA});
			}

			return actionHandler(url);
		})
	);
}

function postUrls() {
	return vi
		.mocked(fetch)
		.mock.calls.filter(([, init]) => init?.method === 'POST')
		.map(([url]) => url);
}

function failedExecutionResponse() {
	return Response.json({
		errors: [],
		execution: {
			failedStepId: 'a',
			status: 'FAILED',
			steps: [
				{
					stepId: 'a',
					operation: 'noop',
					status: 'FAILED',
					result: null,
					error: {
						code: 'STEP_EXECUTION_FAILED',
						message: 'Noop step failed',
					},
				},
			],
			workflowId: 't',
		},
	});
}

async function waitForEnabled(testId: string) {
	const button = screen.getByTestId<HTMLButtonElement>(testId);

	await waitFor(() => {
		expect(button.disabled).toBe(false);
	});

	return button;
}

async function renderForExecute(value = MINIMAL_WORKFLOW_JSON) {
	render(<WorkflowJsonEditor {...defaultProps} value={value} />);

	return waitForEnabled('workflow-json-execute');
}

beforeEach(() => {
	_resetSchemaForTest();
	stubFetch((url) => {
		if (url === defaultProps.executeResourceURL) {
			return succeededExecutionResponse();
		}

		expect(url).toBe(defaultProps.planResourceURL);

		return planResponse();
	});
});

afterEach(() => {
	vi.restoreAllMocks();
	vi.unstubAllGlobals();
});

describe('WorkflowJsonEditor layout', () => {
	it('renders three canonical action testids (load/plan/execute)', () => {
		render(<WorkflowJsonEditor {...defaultProps} />);

		expect(screen.getByTestId('workflow-json-load-sample')).not.toBeNull();
		expect(screen.queryByTestId('workflow-json-validate')).toBeNull();
		expect(screen.getByTestId('workflow-json-plan')).not.toBeNull();
		expect(screen.getByTestId('workflow-json-execute')).not.toBeNull();
	});

	it('renders Plan and Execute buttons disabled initially while schema loads', () => {
		render(<WorkflowJsonEditor {...defaultProps} />);

		expect(
			(screen.getByTestId('workflow-json-plan') as HTMLButtonElement)
				.disabled
		).toBe(true);
		expect(
			(screen.getByTestId('workflow-json-execute') as HTMLButtonElement)
				.disabled
		).toBe(true);
	});

	it('does NOT render deleted testids (copy/schema)', () => {
		render(<WorkflowJsonEditor {...defaultProps} />);

		expect(screen.queryByTestId('workflow-json-copy-json')).toBeNull();
		expect(
			screen.queryByTestId('workflow-json-download-schema')
		).toBeNull();
	});

	it('renders Sample workflow label via i18n (no hardcoded English)', () => {
		const labelText = i18n('workflow-json-sample-workflow-label');

		render(<WorkflowJsonEditor {...defaultProps} />);

		expect(screen.getByText(labelText)).not.toBeNull();
	});

	it('renders the sample select and Load sample button', () => {
		render(<WorkflowJsonEditor {...defaultProps} />);

		expect(
			screen.getByTestId('workflow-json-sample-select')
		).not.toBeNull();
		expect(screen.getByTestId('workflow-json-load-sample')).not.toBeNull();
	});

	it('renders the textarea with the provided value', () => {
		render(<WorkflowJsonEditor {...defaultProps} value='{"test": true}' />);

		const textarea = screen.getByTestId(
			'workflow-json-textarea'
		) as HTMLTextAreaElement;

		expect(textarea.value).toBe('{"test": true}');
	});

	it('calls onChange when the textarea value changes', () => {
		const handleChange = vi.fn();

		render(
			<WorkflowJsonEditor {...defaultProps} onChange={handleChange} />
		);

		const textarea = screen.getByTestId('workflow-json-textarea');

		fireEvent.change(textarea, {target: {value: '{"changed": true}'}});

		expect(handleChange).toHaveBeenCalledWith('{"changed": true}');
	});

	it('disables Load sample when no sample is available', async () => {
		vi.resetModules();

		try {
			vi.doMock(
				'../../../src/main/resources/META-INF/resources/js/utils/workflowJsonWorkspace',
				async (importOriginal) => ({
					...(await importOriginal<
						typeof import('../../../src/main/resources/META-INF/resources/js/utils/workflowJsonWorkspace')
					>()),
					getWorkflowJsonSamples: () => [],
				})
			);

			const {default: Editor} = await import(
				'../../../src/main/resources/META-INF/resources/js/components/WorkflowJsonEditor'
			);

			render(<Editor {...defaultProps} />);

			const loadButton = screen.getByTestId<HTMLButtonElement>(
				'workflow-json-load-sample'
			);

			expect(loadButton.disabled).toBe(true);
		}
		finally {
			vi.doUnmock(
				'../../../src/main/resources/META-INF/resources/js/utils/workflowJsonWorkspace'
			);
			vi.resetModules();
		}
	});

	it('loads the selected sample into the textarea via Load sample button', () => {
		const handleChange = vi.fn();

		render(
			<WorkflowJsonEditor {...defaultProps} onChange={handleChange} />
		);

		fireEvent.click(screen.getByTestId('workflow-json-load-sample'));

		expect(handleChange).toHaveBeenCalled();

		const loadedValue = handleChange.mock.calls[0][0] as string;

		expect(loadedValue).toContain('"schemaVersion"');
		expect(loadedValue).toContain('"steps"');
	});

	it('fetches the workflow schema from the fixed endpoint even when given a schemaResourceURL', async () => {
		const props = {...defaultProps, schemaResourceURL: '/unused-schema'};

		render(<WorkflowJsonEditor {...props} />);

		await waitForEnabled('workflow-json-plan');

		const urls = vi.mocked(fetch).mock.calls.map(([url]) => url);

		expect(urls).toContain('/o/ldf-workflow/schema');
		expect(urls).not.toContain(props.schemaResourceURL);
	});

	it('renders the result alert panel only after an action completes', async () => {
		render(
			<WorkflowJsonEditor
				{...defaultProps}
				value={MINIMAL_WORKFLOW_JSON}
			/>
		);

		expect(screen.queryByTestId('workflow-json-result-panel')).toBeNull();

		fireEvent.click(await waitForEnabled('workflow-json-plan'));

		await waitFor(() => {
			expect(
				screen.queryByTestId('workflow-json-result-panel')
			).not.toBeNull();
		});
	});

	it('shows Ajv result in the result pane when Execute is clicked with invalid JSON, without calling the server', async () => {
		fireEvent.click(await renderForExecute('{"not valid json'));

		await waitFor(() => {
			const panel = screen.getByTestId('workflow-json-result-panel');

			expect(panel.className).toContain('alert-danger');

			const badge = screen.getByTestId('workflow-json-result-source');

			expect(badge.className).toContain('workflow-json-source--ajv');
			expect(badge.textContent).toBe(i18n('workflow-json-source-ajv'));
		});

		const fetchMock = global.fetch as ReturnType<typeof vi.fn>;
		const serverCalls = fetchMock.mock.calls.filter(
			([url]: [string]) => url !== '/o/ldf-workflow/schema'
		);

		expect(serverCalls).toHaveLength(0);
	});

	it('shows Ajv empty-variant result when Execute is clicked with empty editor', async () => {
		fireEvent.click(await renderForExecute(''));

		await waitFor(() => {
			const panel = screen.getByTestId('workflow-json-result-panel');

			expect(panel.textContent).toContain(
				i18n('workflow-json-empty-error')
			);
		});

		const fetchMock = global.fetch as ReturnType<typeof vi.fn>;
		const serverCalls = fetchMock.mock.calls.filter(
			([url]: [string]) => url !== '/o/ldf-workflow/schema'
		);

		expect(serverCalls).toHaveLength(0);
	});

	it('links textarea aria-describedby and marks aria-invalid without is-invalid when latest result is Ajv', async () => {
		fireEvent.click(await renderForExecute(''));

		await waitFor(() => {
			const panel = screen.getByTestId('workflow-json-result-panel');
			const textarea = screen.getByTestId('workflow-json-textarea');

			expect(textarea.getAttribute('aria-describedby')).toBe(panel.id);
			expect(textarea.getAttribute('aria-invalid')).toBe('true');
			expect(textarea.className).not.toContain('is-invalid');
		});
	});

	it('clears aria-describedby once the user starts typing again', async () => {
		fireEvent.click(await renderForExecute(''));

		await waitFor(() => {
			expect(
				screen.getByTestId('workflow-json-result-panel')
			).not.toBeNull();
		});

		fireEvent.change(screen.getByTestId('workflow-json-textarea'), {
			target: {value: '{'},
		});

		expect(
			screen
				.getByTestId('workflow-json-textarea')
				.getAttribute('aria-describedby')
		).toBeNull();
	});

	it('does not render the deleted help-text copy', () => {
		render(<WorkflowJsonEditor {...defaultProps} />);

		expect(screen.queryByText('Edit raw workflow JSON here.')).toBeNull();
	});

	it('reports an empty HTTP 500 response from Execute in the danger result summary', async () => {
		stubFetch(() => new Response('', {status: 500}));

		fireEvent.click(await renderForExecute());

		await waitFor(() => {
			const panel = screen.getByTestId('workflow-json-result-panel');

			expect(panel.className).toContain('alert-danger');
			expect(
				screen.getByTestId('workflow-json-result-summary').textContent
			).toContain('Server error: 500');
		});
	});

	it('shows a failed execution as a danger alert with the step error on HTTP 200', async () => {
		const stepError = {
			code: 'STEP_EXECUTION_FAILED',
			message: 'Noop step failed',
		};
		const response = {
			execution: {
				workflowId: 't',
				status: 'FAILED',
				steps: [
					succeededStep,
					{
						stepId: 'b',
						operation: 'noop',
						status: 'FAILED',
						result: null,
						error: stepError,
					},
				],
				failedStepId: 'b',
			},
			errors: [],
		};

		stubFetch((url) => {
			expect(url).toBe(defaultProps.executeResourceURL);

			return Response.json(response);
		});

		const execute = await renderForExecute(
			'{"schemaVersion":"1.0","workflowId":"t","steps":[{"id":"a","operation":"noop","idempotencyKey":"x"},{"id":"b","operation":"noop","idempotencyKey":"y"}]}'
		);

		fireEvent.click(execute);

		const panel = await screen.findByTestId('workflow-json-result-panel');

		expect(
			screen.getByTestId('workflow-json-result-summary').textContent
		).toContain(stepError.message);
		expect(panel.classList).toContain('alert-danger');
		expect(panel.classList).not.toContain('alert-success');
		expect(
			screen.getByTestId('workflow-json-result-title').textContent
		).toBe(actionTitle('workflow-json-action-failed', 'execute-json'));

		fireEvent.click(
			screen.getByTestId('workflow-json-result-toggle-details')
		);

		expect(
			JSON.parse(
				screen.getByTestId('workflow-json-result-body').textContent!
			)
		).toEqual(response);
	});

	it('shows a successful execution as a success alert on HTTP 200', async () => {
		fireEvent.click(await renderForExecute());

		const panel = await screen.findByTestId('workflow-json-result-panel');

		expect(panel.classList).toContain('alert-success');
		expect(
			screen.getByTestId('workflow-json-result-title').textContent
		).toBe(actionTitle('workflow-json-action-completed', 'execute-json'));
	});

	it('reports a 403 authorization message in the danger result summary', async () => {
		stubFetch(() =>
			Response.json(
				{
					errors: [
						{
							code: 'FORBIDDEN',
							message: 'company.create requires an omniadmin.',
							path: '/',
						},
					],
				},
				{status: 403}
			)
		);

		fireEvent.click(await renderForExecute());

		await waitFor(() => {
			const panel = screen.getByTestId('workflow-json-result-panel');

			expect(panel.className).toContain('alert-danger');
			expect(
				screen.getByTestId('workflow-json-result-summary').textContent
			).toContain('company.create requires an omniadmin.');
		});
	});

	it('reports warning tone when Plan returns validation errors on HTTP 200', async () => {
		stubFetch(() =>
			planResponse([
				{
					code: 'UNKNOWN_OPERATION',
					message: 'Unknown workflow operation: noop',
					path: '/steps/0/operation',
				},
			])
		);

		render(
			<WorkflowJsonEditor
				{...defaultProps}
				value={MINIMAL_WORKFLOW_JSON}
			/>
		);

		fireEvent.click(await waitForEnabled('workflow-json-plan'));

		await waitFor(() => {
			const panel = screen.getByTestId('workflow-json-result-panel');

			expect(panel.className).toContain('alert-warning');
			expect(
				screen.getByTestId('workflow-json-result-title').textContent
			).toBe(
				actionTitle(
					'workflow-json-action-completed-with-warnings',
					'plan-json'
				)
			);
		});
	});

	it('adds is-invalid class to textarea when JSON is syntactically broken', async () => {
		render(<WorkflowJsonEditor {...defaultProps} value='{"bad' />);

		const textarea = screen.getByTestId('workflow-json-textarea');

		await waitFor(
			() => {
				expect(textarea.className).toContain('is-invalid');
			},
			{timeout: 500}
		);
	});

	it('does not add is-invalid class when textarea is empty on initial render', async () => {
		render(<WorkflowJsonEditor {...defaultProps} value="" />);

		const textarea = screen.getByTestId('workflow-json-textarea');

		// Wait past the debounce window so liveValidity has settled to 'empty'.

		await new Promise((resolve) => setTimeout(resolve, 400));

		expect(textarea.className).not.toContain('is-invalid');
	});

	it('disables all action buttons while an action is in-flight', async () => {
		let resolveFetch: (value: Response) => void;
		const pending = new Promise<Response>((resolve) => {
			resolveFetch = resolve;
		});

		stubFetch(() => pending);

		fireEvent.click(await renderForExecute());

		const load = screen.getByTestId<HTMLButtonElement>(
			'workflow-json-load-sample'
		);

		await waitFor(() => {
			expect(load.disabled).toBe(true);
			expect(
				(
					screen.getByTestId(
						'workflow-json-execute'
					) as HTMLButtonElement
				).disabled
			).toBe(true);
			expect(
				(screen.getByTestId('workflow-json-plan') as HTMLButtonElement)
					.disabled
			).toBe(true);
			expect(screen.getByTestId('workflow-json-progress')).not.toBeNull();

			const textarea = screen.getByTestId(
				'workflow-json-textarea'
			) as HTMLTextAreaElement;

			expect(textarea.readOnly).toBe(true);

			const workspace = screen
				.getByTestId('workflow-json-execute')
				.closest('[aria-busy]');

			expect(workspace?.getAttribute('aria-busy')).toBe('true');
			expect(workspace?.className).toContain('workflow-json-workspace');
		});

		resolveFetch!(succeededExecutionResponse());

		await waitForEnabled('workflow-json-execute');

		expect(load.disabled).toBe(false);
		expect(screen.queryByTestId('workflow-json-progress')).toBeNull();

		const textareaAfter = screen.getByTestId(
			'workflow-json-textarea'
		) as HTMLTextAreaElement;

		expect(textareaAfter.readOnly).toBe(false);

		const workspaceAfter = screen
			.getByTestId('workflow-json-execute')
			.closest('[aria-busy]');

		expect(workspaceAfter?.getAttribute('aria-busy')).toBe('false');
		expect(workspaceAfter?.className).toContain('workflow-json-workspace');
	});

	it('disables plan and execute when schema fetch fails', async () => {
		vi.mocked(fetch).mockRejectedValue(new Error('Network error'));

		render(<WorkflowJsonEditor {...defaultProps} />);

		await waitFor(() => {
			expect(
				(screen.getByTestId('workflow-json-plan') as HTMLButtonElement)
					.disabled
			).toBe(true);
			expect(
				(
					screen.getByTestId(
						'workflow-json-execute'
					) as HTMLButtonElement
				).disabled
			).toBe(true);

			const banner = screen.getByRole('alert');

			expect(banner.className).toContain('alert-danger');
			expect(banner.textContent).toBe(
				i18n('workflow-json-schema-unavailable')
			);
		});
	});
});

describe('WorkflowJsonEditor schema loading', () => {
	beforeEach(() => {
		vi.useFakeTimers();
	});
	afterEach(() => {
		vi.useRealTimers();
	});

	function expectActionsDisabled(disabled: boolean) {
		for (const id of ['workflow-json-plan', 'workflow-json-execute']) {
			expect
				.soft(screen.getByTestId<HTMLButtonElement>(id).disabled)
				.toBe(disabled);
		}
	}

	async function debounce() {
		await act(async () => {
			await vi.advanceTimersByTimeAsync(300);
		});
	}

	it.each([
		['after typing valid JSON', false],
		['after clearing the edit during the retry', true],
	] as const)('recovers the schema %s', async (_, clear) => {
		const retry = Promise.withResolvers<Response>();
		vi.mocked(fetch)
			.mockResolvedValueOnce(new Response(null, {status: 503}))
			.mockReturnValueOnce(retry.promise);

		await act(async () => {
			render(<WorkflowJsonEditor {...defaultProps} />);
		});
		expect(screen.getByRole('alert').textContent).toBe(
			i18n('workflow-json-schema-unavailable')
		);
		expectActionsDisabled(true);
		const textarea = screen.getByTestId('workflow-json-textarea');
		fireEvent.change(textarea, {target: {value: MINIMAL_WORKFLOW_JSON}});
		await debounce();
		expect(vi.mocked(fetch).mock.calls.map(([url]) => url)).toEqual([
			'/o/ldf-workflow/schema',
			'/o/ldf-workflow/schema',
		]);
		if (clear) {
			fireEvent.change(textarea, {target: {value: ''}});
		}
		await act(async () => {
			retry.resolve(Response.json({schema: VALID_SCHEMA}));
		});
		expect(screen.getByTestId('workflow-json-textarea')).toBe(textarea);
		expect.soft(screen.queryByRole('alert')).toBeNull();
		expectActionsDisabled(false);
	});

	function expectSchemaGets(count: number) {
		expect(
			vi
				.mocked(fetch)
				.mock.calls.map(([url, init]) => [url, init?.method ?? 'GET'])
		).toEqual(Array(count).fill(['/o/ldf-workflow/schema', 'GET']));
	}

	async function renderWithFailedSchemaRetry() {
		vi.mocked(fetch)
			.mockResolvedValueOnce(new Response(null, {status: 503}))
			.mockResolvedValueOnce(new Response(null, {status: 503}));

		await act(async () => {
			render(<WorkflowJsonEditor {...defaultProps} />);
		});
		expect(screen.getByRole('alert').textContent).toBe(
			i18n('workflow-json-schema-unavailable')
		);
		expectActionsDisabled(true);

		return screen.getByTestId<HTMLTextAreaElement>(
			'workflow-json-textarea'
		);
	}

	it('keeps the alert and actions disabled when the schema retry after typing fails', async () => {
		const textarea = await renderWithFailedSchemaRetry();
		fireEvent.change(textarea, {target: {value: MINIMAL_WORKFLOW_JSON}});
		await debounce();

		expectSchemaGets(2);
		expect(screen.getByRole('alert').textContent).toBe(
			i18n('workflow-json-schema-unavailable')
		);
		expectActionsDisabled(true);
	});

	it('retries the schema when loading the same sample again', async () => {
		const textarea = await renderWithFailedSchemaRetry();
		const load = screen.getByTestId('workflow-json-load-sample');
		fireEvent.click(load);
		await debounce();
		expectSchemaGets(2);
		expect(screen.getByRole('alert').textContent).toBe(
			i18n('workflow-json-schema-unavailable')
		);
		expectActionsDisabled(true);
		expect(textarea.classList).toContain('is-invalid');
		const sample = textarea.value;
		expect(sample).not.toBe('');

		fireEvent.click(load);
		await debounce();
		expect(textarea.value).toBe(sample);
		expectSchemaGets(3);
		expect(screen.queryByRole('alert')).toBeNull();
		expectActionsDisabled(false);
		expect(textarea.classList).not.toContain('is-invalid');
	});

	it('keeps actions disabled after the empty debounce while the first schema request is pending', async () => {
		const schema = Promise.withResolvers<Response>();
		vi.mocked(fetch).mockReturnValueOnce(schema.promise);
		render(<WorkflowJsonEditor {...defaultProps} />);
		expectActionsDisabled(true);
		await debounce();
		expectActionsDisabled(true);
		await act(async () => {
			schema.resolve(Response.json({schema: VALID_SCHEMA}));
		});
		expectActionsDisabled(false);
	});
});

describe('WorkflowJsonEditor actions', () => {
	it.each([
		['invalid JSON', '{', 1],
		['empty text', '', 1],
		['a rejected fetch', MINIMAL_WORKFLOW_JSON + ' ', 2],
	] as const)(
		'allows another Execute after %s',
		async (failure, value, posts) => {
			const execute = await renderForExecute(value);
			if (failure === 'a rejected fetch') {
				vi.mocked(fetch).mockRejectedValueOnce(
					new Error('Network error')
				);
			}

			fireEvent.click(execute);
			expect(
				(await screen.findByTestId('workflow-json-result-panel'))
					.classList
			).toContain('alert-danger');
			fireEvent.change(screen.getByTestId('workflow-json-textarea'), {
				target: {value: MINIMAL_WORKFLOW_JSON},
			});
			await act(async () => {
				execute.click();
			});

			expect(postUrls()).toEqual(
				Array(posts).fill(defaultProps.executeResourceURL)
			);
			expect(
				screen.getByTestId('workflow-json-result-panel').classList
			).toContain('alert-success');
		}
	);

	it('sends one POST for two Execute clicks in one act', async () => {
		const execute = await renderForExecute();
		await act(async () => {
			execute.click();
			execute.click();
		});
		expect(postUrls()).toEqual([defaultProps.executeResourceURL]);
	});

	it('only sends Plan when Plan and Execute are clicked in that order', async () => {
		const execute = await renderForExecute();
		const plan = await waitForEnabled('workflow-json-plan');
		await act(async () => {
			plan.click();
			execute.click();
		});
		expect(postUrls()).toEqual([defaultProps.planResourceURL]);
	});

	it('keeps the failed Execute result and ignores a same-act Plan click', async () => {
		const pendingPlan = Promise.withResolvers<Response>();
		stubFetch((url) =>
			url === defaultProps.planResourceURL
				? pendingPlan.promise
				: failedExecutionResponse()
		);
		const execute = await renderForExecute();
		const plan = await waitForEnabled('workflow-json-plan');
		await act(async () => {
			execute.click();
			plan.click();
		});
		expect(
			screen.getByTestId('workflow-json-result-panel').classList
		).toContain('alert-danger');
		await act(async () => {
			pendingPlan.resolve(planResponse());
		});
		expect.soft(postUrls()).toEqual([defaultProps.executeResourceURL]);
		expect(
			screen.getByTestId('workflow-json-result-panel').classList
		).toContain('alert-danger');
		expect(
			screen.getByTestId('workflow-json-result-source').classList
		).toContain('workflow-json-source--execute');
	});

	it('ignores Load sample clicked immediately after Execute in one act', async () => {
		const pending = Promise.withResolvers<Response>();
		stubFetch(() => pending.promise);
		const execute = await renderForExecute();
		const load = screen.getByTestId('workflow-json-load-sample');
		const textarea = screen.getByTestId<HTMLTextAreaElement>(
			'workflow-json-textarea'
		);
		await act(async () => {
			execute.click();
			load.click();
		});
		expect.soft(textarea.value).toBe(MINIMAL_WORKFLOW_JSON);
		expect
			.soft(screen.queryByTestId('workflow-json-result-panel'))
			.toBeNull();
		await act(async () => {
			pending.resolve(succeededExecutionResponse());
		});
		expect(
			screen.getByTestId('workflow-json-result-source').classList
		).toContain('workflow-json-source--execute');
		expect(
			screen.getByTestId('workflow-json-result-panel').classList
		).toContain('alert-success');
		expect(textarea.value).toBe(MINIMAL_WORKFLOW_JSON);
	});

	it('replaces the previous success with the placeholder while a second Execute is pending', async () => {
		const execute = await renderForExecute();
		const region = screen.getByRole('status');
		expect(region.getAttribute('aria-live')).toBe('polite');
		expect(region.childNodes).toHaveLength(0);
		fireEvent.click(execute);
		expect(
			(await screen.findByTestId('workflow-json-result-panel')).classList
		).toContain('alert-success');
		expect(screen.getByRole('status')).toBe(region);
		expect(
			region.contains(screen.getByTestId('workflow-json-result-panel'))
		).toBe(true);
		const pending = Promise.withResolvers<Response>();
		vi.mocked(fetch).mockReturnValueOnce(pending.promise);
		fireEvent.click(execute);
		await screen.findByTestId('workflow-json-progress');
		expect(screen.getByRole('status')).toBe(region);
		expect(region.childNodes).toHaveLength(0);
		expect.soft(document.querySelector('.alert-success')).toBeNull();
		expect
			.soft(screen.queryByTestId('workflow-json-result-panel'))
			.toBeNull();
		expect
			.soft(screen.queryByTestId('workflow-json-result-placeholder'))
			.not.toBeNull();
		await act(async () => {
			pending.resolve(failedExecutionResponse());
		});
		expect(screen.getByRole('status')).toBe(region);
		expect(
			region.contains(screen.getByTestId('workflow-json-result-panel'))
		).toBe(true);
		expect(
			screen.getByTestId('workflow-json-result-panel').classList
		).toContain('alert-danger');
		expect(
			screen.queryByTestId('workflow-json-result-placeholder')
		).toBeNull();
	});

	it('shows Execute rejected by server validation on HTTP 200 as failed', async () => {
		const error = {
			code: 'UNKNOWN_OPERATION',
			message: 'Unknown workflow operation: noop',
			path: '/steps/0/operation',
		};
		stubFetch(() => Response.json({execution: null, errors: [error]}));
		fireEvent.click(await renderForExecute());
		const panel = await screen.findByTestId('workflow-json-result-panel');
		expect.soft(panel.classList).toContain('alert-danger');
		expect
			.soft(screen.getByTestId('workflow-json-result-title').textContent)
			.toBe(actionTitle('workflow-json-action-failed', 'execute-json'));
		expect(
			screen.getByTestId('workflow-json-result-errors').textContent
		).toContain(error.message);
	});
});

describe('WorkflowJsonEditor layout structure', () => {
	it('renders an upper toolbar region containing Plan and Execute buttons', () => {
		const {container} = render(<WorkflowJsonEditor {...defaultProps} />);

		const toolbar = container.querySelector(
			'[data-testid="workflow-json-toolbar"]'
		);

		expect(toolbar).not.toBeNull();

		const toolbarPlan = toolbar?.querySelector(
			'[data-testid="workflow-json-plan"]'
		);
		const toolbarExecute = toolbar?.querySelector(
			'[data-testid="workflow-json-execute"]'
		);

		expect(toolbarPlan).not.toBeNull();
		expect(toolbarExecute).not.toBeNull();
	});

	it('renders editor and result panes as grid siblings inside the sheet', () => {
		const {container} = render(<WorkflowJsonEditor {...defaultProps} />);

		const grid = container.querySelector('.workflow-json-split');

		expect(grid).not.toBeNull();

		const panes = grid?.querySelectorAll('.workflow-json-pane');

		expect(panes?.length).toBe(2);
	});

	it('does not render the legacy bottom action bar', () => {
		const {container} = render(<WorkflowJsonEditor {...defaultProps} />);

		expect(container.querySelector('.workflow-json-action-bar')).toBeNull();
	});

	it('renders a result-pane placeholder before the first action', () => {
		render(<WorkflowJsonEditor {...defaultProps} />);

		const placeholder = screen.getByTestId(
			'workflow-json-result-placeholder'
		);

		expect(placeholder.textContent).toBe(
			i18n('workflow-json-result-placeholder')
		);
	});

	it('renders the toolbar Console tag via i18n (not the raw key)', () => {
		const tag = i18n('workflow-json-console-tag');

		const {container} = render(<WorkflowJsonEditor {...defaultProps} />);

		const tagEl = container.querySelector('.workflow-json-toolbar-tag');

		expect(tagEl?.textContent).toBe(tag);
	});
});
