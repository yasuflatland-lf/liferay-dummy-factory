import {act, renderHook, waitFor} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {useApiData} from '../../../src/main/resources/META-INF/resources/js/hooks/useApiData';

const disabledState = {data: [], error: null, loading: false};
const options = [{label: 'Editor', value: '123'}];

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

		await waitFor(() => expect(result.current.data).toEqual(options));
		expect(fetch).toHaveBeenCalledTimes(1);
	});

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

		await waitFor(() => expect(result.current.data).toEqual(options));

		rerender(false);

		expect(disabledRenders[0]).toEqual(disabledState);
		expect(result.current).toEqual(disabledState);
		expect(fetch).toHaveBeenCalledTimes(1);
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

		await act(() => b.resolve(Response.json(optionsB)));
		expect(result.current.data).toEqual(optionsB);

		await act(() => a.resolve(Response.json([{label: 'A', value: 'A'}])));
		expect(result.current.data).toEqual(optionsB);
	});
});
