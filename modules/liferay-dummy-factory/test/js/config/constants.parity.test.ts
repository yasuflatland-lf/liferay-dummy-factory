import fs from 'node:fs';
import path from 'node:path';
import {expect, it} from 'vitest';

import {MAX_COUNT} from '../../../src/main/resources/META-INF/resources/js/config/constants';

it('matches the frontend MAX_COUNT to BatchSpec.MAX_COUNT', () => {
	const source = fs.readFileSync(
		path.resolve(
			__dirname,
			'../../../src/main/java/com/liferay/support/tools/service/BatchSpec.java'
		),
		'utf8'
	);
	const declaration = source.match(
		/^\s*public static final int MAX_COUNT\s*=\s*(\d[\d_]*)\s*;/m
	);

	if (!declaration) {
		throw new Error('Missing MAX_COUNT declaration in BatchSpec.java');
	}

	expect(MAX_COUNT).toBe(Number(declaration[1].replaceAll('_', '')));
});
