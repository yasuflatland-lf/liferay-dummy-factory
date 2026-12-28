import {act, fireEvent, render, screen} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import App from '../../src/main/resources/META-INF/resources/js/App';
import EntityForm from '../../src/main/resources/META-INF/resources/js/components/EntityForm';
import {getEntityConfig} from '../../src/main/resources/META-INF/resources/js/config/entities';
import {
	RunningEntitiesContext,
	useRunningEntitiesState,
} from '../../src/main/resources/META-INF/resources/js/hooks/useRunningEntities';
import {translate} from '../../src/main/resources/META-INF/resources/js/utils/i18n';

const resources = {
	actionResourceURLs: {'/ldf/org': '/o/org'},
	dataResourceURL: '/o/data',
	progressResourceURL: '/o/progress',
};

const {getByTestId: get, queryByTestId: query} = screen;

function startOrg() {
	fireEvent.change(get('org-count-input'), {target: {value: '2'}});
	fireEvent.change(get('org-base-name-input'), {target: {value: 'Branch'}});
	fireEvent.click(get('org-submit'));
	expect(get<HTMLButtonElement>('org-submit').disabled).toBe(true);
}

async function advance(ms: number) {
	await act(async () => {
		await vi.advanceTimersByTimeAsync(ms);
	});
}

async function click(id: string) {
	await act(async () => {
		fireEvent.click(get(id));
	});
}

function markedEntities() {
	const running = translate('running');
	expect(running).not.toBe('running');

	return screen
		.getAllByTestId(/^entity-selector-/)
		.filter((button) => button.textContent?.includes(running));
}

describe('App entity forms', () => {
	let percent: number;
	let pending: PromiseWithResolvers<Response>;

	beforeEach(() => {
		vi.useFakeTimers();
		percent = 45;
		pending = Promise.withResolvers<Response>();
		vi.stubGlobal(
			'fetch',
			vi.fn(async (url: string, init?: RequestInit) => {
				if (init?.method === 'POST') {
					return pending.promise;
				}
				if (url.startsWith('/o/progress&')) {
					return Response.json({percent});
				}
				if (url === '/o/ldf-workflow/schema') {
					return Response.json({schema: {type: 'object'}});
				}
				return Response.json([]);
			})
		);
	});

	afterEach(() => {
		vi.useRealTimers();
		vi.unstubAllGlobals();
	});

	async function finishOrg(success = true) {
		await act(async () => {
			pending.resolve(
				Response.json(success ? {success} : {success, error: 'Failed'})
			);
		});
	}

	const switches = [
		[
			'ROLES',
			'entity-selector-ROLES',
			'entity-selector-ORG',
			'roles-submit',
		],
		[
			'Workflow JSON',
			'app-tab-workflow-json',
			'app-tab-create-entities',
			'workflow-json-textarea',
		],
	];

	it.each(switches)(
		'keeps input, progress and the result across switches to %s',
		async (_, away, back, visible) => {
			render(<App {...resources} />);
			startOrg();
			await advance(1000);
			expect(get('org-progress').textContent).toContain('45%');

			await click(away);
			expect(get(visible).closest('[hidden]')).toBeNull();
			expect(get('org-submit').closest('[hidden]')).not.toBeNull();

			percent = 75;
			await advance(1000);
			await click(back);
			expect(get('org-submit').closest('[hidden]')).toBeNull();
			expect(get<HTMLInputElement>('org-count-input').value).toBe('2');
			expect(get<HTMLInputElement>('org-base-name-input').value).toBe(
				'Branch'
			);
			expect(get('org-progress').textContent).toContain('75%');

			await click(away);
			await finishOrg();
			expect(get('org-result').closest('[hidden]')).not.toBeNull();
			await advance(6000);
			await click(back);
			expect(get('org-result').closest('[hidden]')).toBeNull();
			expect(get('org-result').classList).toContain('alert-success');
			await advance(4900);
			expect(get('org-result').classList).toContain('alert-success');
			await advance(100);
			expect(query('org-result')).toBeNull();
			expect(
				vi
					.mocked(fetch)
					.mock.calls.filter(([, init]) => init?.method === 'POST')
					.map(([url]) => url)
			).toEqual(['/o/org']);
		}
	);

	const parentId = 'org-parent-organization-id-select';
	const parent = {label: 'Parent', value: '12'};

	async function renderApp() {
		await act(async () => {
			render(<App {...resources} />);
		});
	}

	it.each(switches)(
		'refreshes options and keeps the selected parent after visiting %s',
		async (_, away, back) => {
			vi.mocked(fetch).mockResolvedValueOnce(Response.json([parent]));
			await renderApp();
			fireEvent.change(get(parentId), {target: {value: parent.value}});
			expect(get<HTMLSelectElement>(parentId).value).toBe(parent.value);

			await click(away);
			vi.mocked(fetch).mockResolvedValueOnce(
				Response.json([parent, {label: 'New', value: '34'}])
			);
			await click(back);
			const select = get<HTMLSelectElement>(parentId);
			expect(
				Array.from(select.options, (option) => option.value)
			).toContain('34');
			expect(select.value).toBe(parent.value);
		}
	);

	it('retries a failed parent options request on return', async () => {
		vi.mocked(fetch).mockRejectedValueOnce(
			new Error('Options unavailable')
		);
		await renderApp();
		expect(screen.getByText('Options unavailable').classList).toContain(
			'alert-danger'
		);

		await click('entity-selector-ROLES');
		vi.mocked(fetch).mockResolvedValueOnce(Response.json([parent]));
		await click('entity-selector-ORG');
		expect(screen.queryByText('Options unavailable')).toBeNull();
		const select = get<HTMLSelectElement>(parentId);
		expect(select.disabled).toBe(false);
		fireEvent.change(select, {target: {value: parent.value}});
		expect(select.value).toBe(parent.value);
	});

	it('mounts forms on first visit and keeps them hidden after leaving', async () => {
		render(<App {...resources} />);
		expect(query('users-submit')).toBeNull();
		await click('entity-selector-USERS');
		const users = get('users-submit');
		expect(users.closest('[hidden]')).toBeNull();
		await click('entity-selector-ROLES');
		expect(query('users-submit')).toBe(users);
		expect(users.closest('[hidden]')).not.toBeNull();
		expect(query('wcm-submit')).toBeNull();
	});

	it.each(['success', 'danger'])(
		'marks only the running entity until an alert-%s response',
		async (type) => {
			render(<App {...resources} />);
			expect(markedEntities()).toEqual([]);
			startOrg();
			expect(markedEntities()).toEqual([get('entity-selector-ORG')]);
			await click('entity-selector-ROLES');
			expect(markedEntities()).toEqual([get('entity-selector-ORG')]);
			await finishOrg(type === 'success');
			expect(get('org-result').classList).toContain(`alert-${type}`);
			expect(markedEntities()).toEqual([]);
		}
	);

	it('clears the running flag when a pending form unmounts', () => {
		function Harness({show}: {show: boolean}) {
			const state = useRunningEntitiesState();

			return (
				<RunningEntitiesContext.Provider value={state}>
					<output>{String(state.runningEntities.has('ORG'))}</output>
					{show && (
						<EntityForm
							{...resources}
							config={getEntityConfig('ORG')!}
						/>
					)}
				</RunningEntitiesContext.Provider>
			);
		}

		const {rerender} = render(<Harness show />);
		startOrg();
		expect(screen.getByRole('status').textContent).toBe('true');
		rerender(<Harness show={false} />);
		expect(screen.getByRole('status').textContent).toBe('false');
	});

	it('uses unique ids and toggles only the visible checkbox through its label', async () => {
		render(<App {...resources} />);
		await click('entity-selector-USERS');
		const users = get<HTMLInputElement>('users-faker-enable-toggle');
		await click('entity-selector-MB_REPLY');
		const reply = get<HTMLInputElement>('mb-reply-faker-enable-toggle');
		expect(get('users-faker-enable-toggle')).toBe(users);
		expect(users.closest('[hidden]')).not.toBeNull();
		expect(reply.closest('[hidden]')).toBeNull();
		expect(users.checked).toBe(false);
		expect(reply.checked).toBe(false);
		fireEvent.click(reply.closest('label')!);
		expect(reply.checked).toBe(true);
		expect(users.checked).toBe(false);

		const ids = Array.from(
			document.querySelectorAll('[id]'),
			(element) => element.id
		);
		expect(new Set(ids).size).toBe(ids.length);
	});

	it('keeps focus in ROLES when the hidden ORG run completes', async () => {
		render(<App {...resources} />);
		startOrg();
		await click('entity-selector-ROLES');
		const input = get('roles-base-name-input');
		input.focus();
		expect(document.activeElement).toBe(input);
		await finishOrg();
		expect(get('org-result').closest('[hidden]')).not.toBeNull();
		expect(get('org-result').classList).toContain('alert-success');
		expect(document.activeElement).toBe(input);
	});
});
