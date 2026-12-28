import {describe, expect, it} from 'vitest';

import {ENTITY_TYPES} from '../../src/main/resources/META-INF/resources/js/config/constants';
import {ENTITY_CONFIGS} from '../../src/main/resources/META-INF/resources/js/config/entities';
import {validateField} from '../../src/main/resources/META-INF/resources/js/utils/validation';

const countFields = Object.entries(ENTITY_CONFIGS).flatMap(
	([entityType, config]) =>
		config.fields
			.filter((field) => field.name === 'count')
			.map((field) => ({entityType, field}))
);

describe('entity count validation', () => {
	it('covers count fields including Pages and Web Content', () => {
		const entityTypes = countFields.map(({entityType}) => entityType);

		expect(entityTypes).toContain(ENTITY_TYPES.PAGES);
		expect(entityTypes).toContain(ENTITY_TYPES.WCM);
	});

	for (const {entityType, field} of countFields) {
		describe(entityType, () => {
			it('accepts 1', () => {
				expect(validateField('1', field)).toBeNull();
			});

			it('requires a count for empty input', () => {
				const key = 'this-field-is-required';
				const text = Liferay.Language.get(key);

				expect(text).not.toBe(key);
				expect(validateField('', field)).toBe(text);
			});

			it.each(['1.5', '1001.5'])(
				'rejects %s with the digits message before checking the maximum',
				(value) => {
					const key = 'please-enter-a-valid-number';
					const text = Liferay.Language.get(key);

					expect(text).not.toBe(key);
					expect(validateField(value, field)).toBe(text);
				}
			);

			it('accepts 1000', () => {
				expect(validateField('1000', field)).toBeNull();
			});

			it('rejects 1001 with the translated upper bound message', () => {
				const key = 'count-must-be-at-most-1000';
				const text = Liferay.Language.get(key);

				expect(validateField('1001', field)).toBe(text);
				expect(text).not.toBe(key);
				expect(text).toBe('Count Must Be 1000 or Less');
			});

			it('rejects 0 with the translated minimum message', () => {
				const key = 'value-must-be-greater-than-0';
				const text = Liferay.Language.get(key);

				expect(text).not.toBe(key);
				expect(validateField('0', field)).toBe(text);
			});
		});
	}
});
