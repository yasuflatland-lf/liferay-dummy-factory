import {act, renderHook} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {useProgress} from '../../../src/main/resources/META-INF/resources/js/hooks/useProgress';

beforeEach(() => {
	vi.useFakeTimers();
});

afterEach(() => {
	vi.clearAllTimers();
	vi.useRealTimers();
	vi.unstubAllGlobals();
	vi.restoreAllMocks();
});

function startRun() {
	const first = Promise.withResolvers<Response>();
	const poll = vi
		.fn<typeof fetch>()
		.mockReturnValueOnce(first.promise)
		.mockImplementation(async () => Response.json({percent: 35}));
	vi.stubGlobal('fetch', poll);
	const {result, unmount} = renderHook(() =>
		useProgress('/ldf/progress?resource=1')
	);
	act(() => result.current.start('A'));
	return {first, poll, result, unmount};
}

async function tick() {
	await act(async () => {
		await vi.advanceTimersByTimeAsync(1000);
	});
}

describe('useProgress', () => {
	it('stops polling when the current run reaches 100 percent', async () => {
		const {first, poll, result} = startRun();
		await tick();
		await act(async () => first.resolve(Response.json({percent: 100})));
		expect(result.current.percent).toBe(100);
		expect(result.current.running).toBe(false);
		await tick();
		expect(poll).toHaveBeenCalledOnce();
	});

	it('warns once and stops when the current poll rejects', async () => {
		const warn = vi.spyOn(console, 'warn').mockImplementation(() => {});
		const {first, poll, result} = startRun();
		await tick();
		await act(async () => first.reject(new Error('Poll failed')));
		expect(result.current.running).toBe(false);
		await tick();
		expect(warn).toHaveBeenCalledOnce();
		expect(poll).toHaveBeenCalledOnce();
	});

	it.each(['completion', 'rejection'])(
		'ignores a late %s from run A while B continues polling',
		async (outcome) => {
			const warn = vi.spyOn(console, 'warn').mockImplementation(() => {});
			const {first, poll, result} = startRun();
			await tick();
			act(() => {
				result.current.reset();
				result.current.start('B');
			});
			await tick();
			expect(result.current.percent).toBe(35);
			await act(async () => {
				if (outcome === 'completion') {
					first.resolve(Response.json({percent: 100}));
				}
				else {
					first.reject(new Error('Run A failed'));
				}
			});
			expect(result.current.percent).toBe(35);
			expect(result.current.running).toBe(true);
			expect(warn).not.toHaveBeenCalled();
			await tick();
			expect(poll).toHaveBeenCalledTimes(3);
			expect(
				new URL(
					String(poll.mock.calls[2][0]),
					window.location.origin
				).searchParams.get('progressId')
			).toBe('B');
		}
	);

	it('leaves progress at zero when a response arrives after reset', async () => {
		const {first, result} = startRun();
		await tick();
		act(() => result.current.reset());
		await act(async () => first.resolve(Response.json({percent: 70})));
		expect(result.current.percent).toBe(0);
		expect(result.current.running).toBe(false);
	});

	it('only polls the latest run after two starts', async () => {
		const {poll, result} = startRun();
		act(() => result.current.start('B'));
		await tick();
		expect(poll).toHaveBeenCalledOnce();
		expect(String(poll.mock.calls[0][0])).toContain('progressId=B');
	});

	it('ignores a rejection after unmount', async () => {
		const warn = vi.spyOn(console, 'warn').mockImplementation(() => {});
		const {first, unmount} = startRun();
		await tick();
		unmount();
		await act(async () => first.reject(new Error('Late failure')));
		expect(warn).not.toHaveBeenCalled();
	});
});
