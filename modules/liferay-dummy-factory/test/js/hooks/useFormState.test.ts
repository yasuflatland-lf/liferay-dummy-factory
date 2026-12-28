import {act, renderHook} from '@testing-library/react';
import {describe, expect, it} from 'vitest';

import {useFormState} from '../../../src/main/resources/META-INF/resources/js/hooks/useFormState';
import {FieldDefinition} from '../../../src/main/resources/META-INF/resources/js/types';

const site: FieldDefinition = {
	label: 'Site',
	name: 'site',
	required: true,
	type: 'select',
};

const vocabulary: FieldDefinition = {
	dependsOn: {field: 'site', paramName: 'groupId'},
	label: 'Vocabulary',
	name: 'vocabulary',
	required: true,
	type: 'select',
};

const category: FieldDefinition = {
	dependsOn: {field: 'vocabulary', paramName: 'vocabularyId'},
	label: 'Category',
	name: 'category',
	required: true,
	type: 'select',
};

function renderForm(fields: FieldDefinition[] = [site, vocabulary]) {
	const {result} = renderHook(() => useFormState(fields));

	act(() => {
		result.current.setValue('site', '1');
		result.current.setValue('vocabulary', '10');
	});

	return result;
}

describe('useFormState', () => {
	it('removes the dependent value when the parent changes', () => {
		const result = renderForm();

		act(() => result.current.setValue('site', '2'));

		expect(result.current.values).toEqual({site: '2'});
	});

	it('removes the dependent value when the parent selection is cleared', () => {
		const result = renderForm();

		act(() => result.current.setValue('site', ''));

		expect(result.current.values).toEqual({site: ''});
	});

	it('clears both levels of a dependency chain and keeps unrelated values regardless of declaration order', () => {
		const title: FieldDefinition = {
			label: 'Title',
			name: 'title',
			required: false,
			type: 'text',
		};
		const result = renderForm([category, vocabulary, site, title]);

		act(() => {
			result.current.setValue('category', '100');
			result.current.setValue('title', 'News');
		});
		act(() => result.current.setValue('site', '2'));

		expect(result.current.values).toEqual({site: '2', title: 'News'});
	});

	it('keeps dependent values and errors when the parent value is unchanged', () => {
		const result = renderForm([site, vocabulary, category]);

		act(() => {
			result.current.validate();
		});
		const errors = result.current.errors;
		expect(errors).toHaveProperty('category');

		act(() => result.current.setValue('site', '1'));

		expect(result.current.values.vocabulary).toBe('10');
		expect(result.current.errors.category).toBe(errors.category);
	});

	it('keeps the field error for the same value and clears it for a changed value', () => {
		const result = renderForm();

		act(() => result.current.setValue('site', ''));
		act(() => {
			result.current.validate();
		});
		const error = result.current.errors.site;
		expect(error.length).toBeGreaterThan(0);

		act(() => result.current.setValue('site', ''));

		expect(result.current.errors.site).toBe(error);

		act(() => result.current.setValue('site', '1'));

		expect(result.current.errors.site).toBe('');
	});

	it('reports a required error after the parent changes', () => {
		const result = renderForm();
		const key = 'this-field-is-required';
		const message = Liferay.Language.get(key);

		expect(message).not.toBe(key);
		expect(message.length).toBeGreaterThan(0);

		act(() => result.current.setValue('site', '2'));
		act(() => {
			expect(result.current.validate()).toBe(false);
		});

		expect(result.current.errors.vocabulary).toBe(message);
	});

	it('removes direct and transitive dependent errors when the parent changes', () => {
		const {result} = renderHook(() =>
			useFormState([site, vocabulary, category])
		);

		act(() => result.current.setValue('site', '1'));
		act(() => {
			result.current.validate();
		});
		expect(result.current.errors).toHaveProperty('vocabulary');
		expect(result.current.errors).toHaveProperty('category');

		act(() => result.current.setValue('site', '2'));

		expect(result.current.errors).not.toHaveProperty('vocabulary');
		expect(result.current.errors).not.toHaveProperty('category');
	});

	it('restores a dependent default when the parent changes', () => {
		const result = renderForm([site, {...vocabulary, defaultValue: 0}]);

		act(() => result.current.setValue('site', '2'));

		expect(result.current.values.vocabulary).toBe('0');
	});
});
