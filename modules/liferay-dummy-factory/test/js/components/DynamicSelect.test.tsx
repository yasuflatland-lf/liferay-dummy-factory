import {render, screen} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import DynamicSelect from '../../../src/main/resources/META-INF/resources/js/components/DynamicSelect';
import {FieldDefinition} from '../../../src/main/resources/META-INF/resources/js/types';

function i18n(key: string): string {
	const text = Liferay.Language.get(key);

	expect(text).not.toBe(key);

	return text;
}

const mockUseApiData = vi.fn();

vi.mock(
	'../../../src/main/resources/META-INF/resources/js/hooks/useApiData',
	() => ({
		useApiData: (...args: unknown[]) => mockUseApiData(...args),
	})
);

const baseField: FieldDefinition = {
	dataSource: '/ldf/data/roles',
	label: 'role',
	name: 'roleId',
	required: false,
	type: 'select',
};

const dependentField: FieldDefinition = {
	dataSource: '/ldf/data/ddm-templates',
	dependsOn: {
		field: 'ddmStructureId',
		paramName: 'structureId',
	},
	label: 'ddm-template',
	name: 'ddmTemplateId',
	required: false,
	type: 'select',
};

function idleApiData() {
	return {
		data: [],
		error: null,
		loading: false,
	};
}

describe('DynamicSelect i18n', () => {
	beforeEach(() => {
		mockUseApiData.mockReset();
	});

	it('renders the parent-selection guidance when dependsOn has no value', () => {
		mockUseApiData.mockReturnValue(idleApiData());

		render(
			<DynamicSelect
				dataResourceURL="/o/data"
				dependsOnValue=""
				field={dependentField}
				onChange={vi.fn()}
				value=""
			/>
		);

		expect(mockUseApiData.mock.calls[0][3]).toBe(false);
		expect(
			screen.getByText(i18n('please-select-parent-first'))
		).not.toBeNull();
	});

	it('disables the select while showing the parent-selection guidance', () => {
		mockUseApiData.mockReturnValue(idleApiData());

		render(
			<DynamicSelect
				dataResourceURL="/o/data"
				dependsOnValue={undefined}
				field={dependentField}
				onChange={vi.fn()}
				testId="wcm-ddm-template-id-select"
				value=""
			/>
		);

		const select = screen.getByTestId(
			'wcm-ddm-template-id-select'
		) as HTMLSelectElement;

		expect(select.disabled).toBe(true);
	});

	it('renders the default Select placeholder option when data is loaded', () => {
		mockUseApiData.mockReturnValue(idleApiData());

		render(
			<DynamicSelect
				dataResourceURL="/o/data"
				field={baseField}
				onChange={vi.fn()}
				value=""
			/>
		);

		const option = screen.getByRole('option', {
			name: i18n('select'),
		}) as HTMLOptionElement;

		expect(mockUseApiData.mock.calls[0][3]).toBe(true);
		expect(option).not.toBeNull();
		expect(option.value).toBe('');
	});

	it('does not render the parent-selection guidance when dependsOnValue is provided', () => {
		mockUseApiData.mockReturnValue(idleApiData());

		render(
			<DynamicSelect
				dataResourceURL="/o/data"
				dependsOnValue="123"
				field={dependentField}
				onChange={vi.fn()}
				value=""
			/>
		);

		expect(mockUseApiData.mock.calls[0][3]).toBe(true);
		expect(mockUseApiData.mock.calls[0][2]).toEqual({structureId: '123'});
		expect(
			screen.queryByText(i18n('please-select-parent-first'))
		).toBeNull();
	});

	it('does not render a select while loading', () => {
		mockUseApiData.mockReturnValue({
			data: [],
			error: null,
			loading: true,
		});

		const {container} = render(
			<DynamicSelect
				dataResourceURL="/o/data"
				field={baseField}
				onChange={vi.fn()}
				value=""
			/>
		);

		expect(container.querySelector('select')).toBeNull();
		expect(container.querySelector('.loading-animation')).not.toBeNull();
	});
});
