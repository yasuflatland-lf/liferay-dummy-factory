import {describe, expect, it} from 'vitest';

import {
	parseFileNames,
	serializeFileNames,
} from '../../../src/main/resources/META-INF/resources/js/utils/fileNames';

describe('file names', () => {
	it('represents an empty list as an empty string', () => {
		expect(parseFileNames('')).toEqual([]);
		expect(serializeFileNames([])).toBe('');
	});

	it('round trips commas and quotes in a JSON array', () => {
		const names = ['Q1,Q2.csv', 'a"b.txt'];
		const value = serializeFileNames(names);
		expect(value).toBe(JSON.stringify(names));
		expect(parseFileNames(value)).toEqual(names);
	});
});
