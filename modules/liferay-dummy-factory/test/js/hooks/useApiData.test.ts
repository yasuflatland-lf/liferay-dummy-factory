import {act, renderHook, waitFor} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {useApiData} from '../../../src/main/resources/META-INF/resources/js/hooks/useApiData';

const disabledState = {data: [], error: null, loading: false};
const options = [{label: 'Editor', value: '123'}];
const loadedState = {data: options, error: null, loading: false};

beforeEach(() => {
	vi.stubGlobal(
		'fetch',
		vi.fn().mockResolvedValue({
			json: async () => options,
			ok: true,
		})
	);
});

afterEach(() => {
	vi.unstubAllGlobals();
});

describe('useApiData', () => {
	it('does not fetch until enabled, then loads options once', async () => {
		const {rerender, result} = renderHook(
			(enabled) =>
				useApiData('/data', '/ldf/data/roles', undefined, enabled),
			{initialProps: false}
		);

		expect(fetch).not.toHaveBeenCalled();
		expect(result.current).toEqual(disabledState);

		rerender(true);

		await waitFor(() => expect(result.current).toEqual(loadedState));
		expect(fetch).toHaveBeenCalledTimes(1);
	});

	it.each(['resourceURL', 'dataSource'] as const)(
		'returns to idle when %s is removed during a request',
		async (missing) => {
			const request = Promise.withResolvers<Response>();
			const idleRenders: ReturnType<typeof useApiData>[] = [];

			vi.stubGlobal('fetch', vi.fn().mockReturnValue(request.promise));

			const {rerender, result} = renderHook(
				(removed: typeof missing | undefined) => {
					const state = useApiData(
						removed === 'resourceURL' ? undefined : '/data',
						removed === 'dataSource' ? undefined : '/ldf/data/roles'
					);

					if (removed) {
						idleRenders.push(state);
					}

					return state;
				},
				{initialProps: undefined}
			);

			expect(result.current.loading).toBe(true);

			rerender(missing);

			expect(idleRenders[0]).toEqual(disabledState);
			expect(result.current).toEqual(disabledState);

			await act(() => request.resolve(Response.json(options)));
			expect(result.current).toEqual(disabledState);
		}
	);

	it('reports the error and stops loading on failure', async () => {
		vi.stubGlobal(
			'fetch',
			vi
				.fn()
				.mockResolvedValue(
					Response.json({error: 'boom', success: false})
				)
		);

		const {result} = renderHook(() =>
			useApiData('/data', '/ldf/data/roles')
		);

		await waitFor(() => expect(result.current.loading).toBe(false));
		expect(result.current).toEqual({
			data: [],
			error: 'boom',
			loading: false,
		});
	});

	it('clears loaded options on the first disabled render', async () => {
		const disabledRenders: ReturnType<typeof useApiData>[] = [];

		const {rerender, result} = renderHook(
			(enabled) => {
				const state = useApiData(
					'/data',
					'/ldf/data/roles',
					undefined,
					enabled
				);

				if (!enabled) {
					disabledRenders.push(state);
				}

				return state;
			},
			{initialProps: true}
		);

		await waitFor(() => expect(result.current).toEqual(loadedState));

		rerender(false);

		expect(disabledRenders[0]).toEqual(disabledState);
		expect(result.current).toEqual(disabledState);
		expect(fetch).toHaveBeenCalledTimes(1);
	});

	it('refetches for a new parent and ignores the previous response', async () => {
		const a = Promise.withResolvers<Response>();
		const b = Promise.withResolvers<Response>();
		const fetchMock = vi.mocked(fetch);

		fetchMock.mockReturnValueOnce(a.promise).mockReturnValueOnce(b.promise);

		const {rerender, result} = renderHook(
			(parent) => useApiData('/data', '/ldf/data/roles', {parent}),
			{initialProps: 'A'}
		);

		expect(fetchMock).toHaveBeenCalledTimes(1);
		const firstURL = new URL(String(fetchMock.mock.calls[0][0]));
		expect(firstURL.searchParams.get('type')).toBe('roles');
		expect(firstURL.searchParams.get('parent')).toBe('A');

		rerender('B');

		expect(fetchMock).toHaveBeenCalledTimes(2);
		const secondURL = new URL(String(fetchMock.mock.calls[1][0]));
		expect(secondURL.searchParams.get('parent')).toBe('B');

		const optionsB = [{label: 'B', value: 'B'}];
		const stateB = {data: optionsB, error: null, loading: false};

		await act(() => b.resolve(Response.json(optionsB)));
		expect(result.current).toEqual(stateB);

		await act(() => a.resolve(Response.json([{label: 'A', value: 'A'}])));
		expect(result.current).toEqual(stateB);
	});

	it('keeps B’s options when A resolves late after re-enabling', async () => {
		const a = Promise.withResolvers<Response>();
		const b = Promise.withResolvers<Response>();

		vi.stubGlobal(
			'fetch',
			vi
				.fn()
				.mockReturnValueOnce(a.promise)
				.mockReturnValueOnce(b.promise)
		);

		const {rerender, result} = renderHook(
			(parent) =>
				useApiData(
					'/data',
					'/ldf/data/roles',
					{parent},
					Boolean(parent)
				),
			{initialProps: 'A'}
		);

		rerender('');
		rerender('B');

		const optionsB = [{label: 'B', value: 'B'}];
		const stateB = {data: optionsB, error: null, loading: false};

		await act(() => b.resolve(Response.json(optionsB)));
		expect(result.current).toEqual(stateB);

		await act(() => a.resolve(Response.json([{label: 'A', value: 'A'}])));
		expect(result.current).toEqual(stateB);
	});
});
