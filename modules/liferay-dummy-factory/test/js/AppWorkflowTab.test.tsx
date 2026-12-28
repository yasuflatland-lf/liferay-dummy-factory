import {act, fireEvent, render, screen, waitFor} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import App from '../../src/main/resources/META-INF/resources/js/App';
import type {WorkflowRequestPayload} from '../../src/main/resources/META-INF/resources/js/types/workflow';
import {_resetSchemaForTest} from '../../src/main/resources/META-INF/resources/js/utils/workflowJsonSchema';

vi.mock(
	'../../src/main/resources/META-INF/resources/js/components/EntityForm',
	() => ({
		default: () => <div data-testid="entity-form" />,
	})
);

const schemaURL = '/o/ldf-workflow/schema';

function openWorkflow() {
	fireEvent.click(screen.getByTestId('app-tab-workflow-json'));
}

function openEntities() {
	fireEvent.click(screen.getByTestId('app-tab-create-entities'));
	expect(screen.getByTestId('entity-form').closest('[hidden]')).toBeNull();
}

function sampleExecutionResponse({steps, workflowId}: WorkflowRequestPayload) {
	return Response.json({
		errors: [],
		execution: {
			failedStepId: null,
			status: 'SUCCEEDED',
			workflowId,
			steps: steps.map(({id, operation}) => ({
				error: null,
				operation,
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
				stepId: id,
			})),
		},
	});
}

function textarea() {
	return screen.getByTestId<HTMLTextAreaElement>('workflow-json-textarea');
}

describe('App workflow tab', () => {
	beforeEach(() => {
		_resetSchemaForTest();
		vi.stubGlobal(
			'fetch',
			vi.fn(async (url: string) => {
				expect(url).toBe(schemaURL);
				return Response.json({
					schema: {
						type: 'object',
						required: ['schemaVersion', 'steps'],
					},
				});
			})
		);
		render(
			<App
				actionResourceURLs={{}}
				dataResourceURL="/o/data"
				progressResourceURL="/o/progress"
			/>
		);
	});
	afterEach(() => {
		vi.unstubAllGlobals();
	});

	it('mounts the editor and fetches the schema only on first opening Workflow', async () => {
		expect(screen.queryByTestId('workflow-json-textarea')).toBeNull();
		expect(vi.mocked(fetch)).not.toHaveBeenCalled();
		openWorkflow();
		expect(textarea().closest('[hidden]')).toBeNull();
		await waitFor(() =>
			expect(
				screen.getByTestId<HTMLButtonElement>('workflow-json-execute')
					.disabled
			).toBe(false)
		);
		expect(vi.mocked(fetch).mock.calls.map(([url]) => url)).toEqual([
			schemaURL,
		]);
	});

	it('loads the sample through the documented button without a proxy', () => {
		openWorkflow();
		expect(textarea().value).toBe('');
		fireEvent.click(screen.getByTestId('workflow-json-load-sample'));
		expect(JSON.parse(textarea().value).steps.length).toBeGreaterThan(0);
		expect(screen.queryByTestId('workflow-json-sample-load')).toBeNull();
	});

	it('keeps a pending Execute, its result and the sample across tab switches', async () => {
		openWorkflow();
		fireEvent.click(screen.getByTestId('workflow-json-load-sample'));
		const sample = textarea().value;
		const pending = Promise.withResolvers<Response>();
		vi.mocked(fetch).mockReturnValueOnce(pending.promise);
		const execute = () =>
			screen.getByTestId<HTMLButtonElement>('workflow-json-execute');
		await waitFor(() => expect(execute().disabled).toBe(false));
		fireEvent.click(execute());
		await screen.findByTestId('workflow-json-progress');
		openEntities();
		const workspace = document.querySelector('.workflow-json-workspace');
		expect.soft(workspace?.closest('[hidden]')).toBeInstanceOf(HTMLElement);
		await act(async () => {
			openWorkflow();
		});
		expect.soft(execute().disabled).toBe(true);
		openEntities();
		await act(async () => {
			pending.resolve(sampleExecutionResponse(JSON.parse(sample)));
		});
		openWorkflow();
		expect(textarea().closest('[hidden]')).toBeNull();
		expect.soft(textarea().value).toBe(sample);
		expect(
			vi
				.mocked(fetch)
				.mock.calls.filter(([, init]) => init?.method === 'POST')
				.map(([url]) => url)
		).toEqual(['/o/ldf-workflow/execute']);
		expect(
			screen.getByTestId('workflow-json-result-panel').classList
		).toContain('alert-success');
		expect(
			screen.getByTestId('workflow-json-result-source').classList
		).toContain('workflow-json-source--execute');
	});
});
