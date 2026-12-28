import {describe, expect, it} from 'vitest';

import {ENTITY_CONFIGS} from '../../src/main/resources/META-INF/resources/js/config/entities';
import {
	ENTITY_LABELS,
	ENTITY_TYPES,
} from '../../src/main/resources/META-INF/resources/js/config/constants';

function collectEntityKeys(): string[] {
	const keys = new Set<string>(Object.values(ENTITY_LABELS));

	for (const config of Object.values(ENTITY_CONFIGS)) {
		keys.add(config.label);
		if (config.helpText) {
			keys.add(config.helpText);
		}

		for (const field of config.fields) {
			keys.add(field.label);
			if (field.group) {
				keys.add(`section.${field.group}`);
			}

			for (const option of field.options ?? []) {
				keys.add(option.label);
			}
			for (const validator of field.validators ?? []) {
				keys.add(validator.message);
			}
		}
	}

	return [...keys];
}

describe('entity config i18n', () => {
	it.each(collectEntityKeys())(
		'%s resolves via Language.properties',
		(key) => {
			const text = Liferay.Language.get(key).trim();
			expect(text).not.toBe(key);
			expect(text.length).toBeGreaterThan(0);
		}
	);
});

describe('tags field presence in entity configs', () => {
	it.each([
		ENTITY_TYPES.WCM,
		ENTITY_TYPES.DOCUMENTS,
		ENTITY_TYPES.MB_THREAD,
		ENTITY_TYPES.MB_REPLY,
	])('%s config contains a tags textarea field', (entityType) => {
		const config = ENTITY_CONFIGS[entityType];
		expect(config).toBeDefined();
		const tagsField = config!.fields.find((f) => f.name === 'tags');
		expect(tagsField).toBeDefined();
		expect(tagsField!.type).toBe('textarea');
	});
});
