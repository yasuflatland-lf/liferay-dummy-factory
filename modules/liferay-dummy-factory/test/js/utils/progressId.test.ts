import {afterEach, describe, expect, it, vi} from 'vitest';

import {createProgressId} from '../../../src/main/resources/META-INF/resources/js/utils/progressId';

afterEach(() => {
	vi.unstubAllGlobals();
});

describe('createProgressId', () => {
	it('produces distinct 32-character lowercase hex ids', () => {
		const ids = Array.from({length: 100}, () => createProgressId());
		for (const id of ids) {
			expect(id).toMatch(/^[0-9a-f]{32}$/);
		}
		expect(new Set(ids).size).toBe(ids.length);
	});

	it('works on HTTP hosts without crypto.randomUUID', () => {
		vi.stubGlobal('crypto', {
			getRandomValues: crypto.getRandomValues.bind(crypto),
			randomUUID: undefined,
		});
		expect(createProgressId()).toMatch(/^[0-9a-f]{32}$/);
	});
});
