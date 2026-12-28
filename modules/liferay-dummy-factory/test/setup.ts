import {cleanup} from '@testing-library/react';
import {readFileSync} from 'fs';
import {resolve} from 'path';
import {afterEach} from 'vitest';

import {parseLanguageProperties} from './languageProperties';

const __dirname = import.meta.dirname;

const languagePropertiesPath = resolve(
	__dirname,
	'../src/main/resources/content/Language.properties'
);

const languageMap = parseLanguageProperties(
	readFileSync(languagePropertiesPath, 'utf-8')
);

(globalThis as any).Liferay = {
	authToken: 'test-auth-token',
	Language: {
		get(key: string): string {
			return languageMap.get(key) ?? key;
		},
	},
};

afterEach(() => {
	cleanup();
});
