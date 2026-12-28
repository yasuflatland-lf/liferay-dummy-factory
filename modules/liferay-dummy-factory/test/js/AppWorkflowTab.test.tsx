import {fireEvent, render, screen, waitFor} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import App from '../../src/main/resources/META-INF/resources/js/App';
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
});
