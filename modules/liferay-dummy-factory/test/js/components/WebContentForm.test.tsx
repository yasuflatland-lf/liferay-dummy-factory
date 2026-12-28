import {act, fireEvent, render, screen} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import EntityForm from '../../../src/main/resources/META-INF/resources/js/components/EntityForm';
import {ENTITY_TYPES} from '../../../src/main/resources/META-INF/resources/js/config/constants';
import {ENTITY_CONFIGS} from '../../../src/main/resources/META-INF/resources/js/config/entities';
import {useProgress} from '../../../src/main/resources/META-INF/resources/js/hooks/useProgress';
import type {SelectOption} from '../../../src/main/resources/META-INF/resources/js/types';
import {
	fetchResource,
	postResource,
} from '../../../src/main/resources/META-INF/resources/js/utils/api';

vi.mock('../../../src/main/resources/META-INF/resources/js/hooks/useProgress');
vi.mock('../../../src/main/resources/META-INF/resources/js/utils/api');

const config = ENTITY_CONFIGS[ENTITY_TYPES.WCM]!;
const options: Record<string, SelectOption[]> = {
	'ddm-structures': [{label: 'Structure', value: '20'}],
	'ddm-templates': [{label: 'Template', value: '30'}],
	'sites': [{label: 'Site', value: '10'}],
};

function change(testId: string, value: string) {
	fireEvent.change(screen.getByTestId(testId), {target: {value}});
}

async function renderForm(createContentsType: string) {
	render(
		<EntityForm
			actionResourceURLs={{[config.actionURL]: '/o/wcm'}}
			config={config}
			dataResourceURL="/o/data"
			progressResourceURL="/o/progress"
		/>
	);

	change('wcm-count-input', '1');
	change('wcm-base-name-input', 'Article');
	await screen.findByTestId('wcm-group-ids-select');
	change('wcm-group-ids-select', '10');
	change('wcm-create-contents-type-select', createContentsType);
}

async function selectStructure() {
	await screen.findByTestId('wcm-ddm-structure-id-select');
	change('wcm-ddm-structure-id-select', '20');
	await screen.findByTestId('wcm-ddm-template-id-select');
}

async function run() {
	await act(async () => {
		fireEvent.click(screen.getByTestId('wcm-submit'));
	});
}

function expectFieldError(testId: string, key = 'this-field-is-required') {
	const text = Liferay.Language.get(key);
	const field = screen.getByTestId(testId).closest('.form-group');

	expect(text).not.toBe(key);
	expect
		.soft(field?.querySelector('.form-feedback-item')?.textContent, testId)
		.toBe(text);
}

function expectSubmitted(data: Record<string, unknown>) {
	expect(postResource).toHaveBeenCalledTimes(1);

	const [url, body] = vi.mocked(postResource).mock.calls[0]!;

	expect(url).toBe('/o/wcm');
	expect(body).toEqual(expect.objectContaining(data));
}

describe('Web Content form submission', () => {
	beforeEach(() => {
		vi.mocked(useProgress).mockReturnValue({
			reset: vi.fn(),
			running: false,
			start: vi.fn(),
		} as unknown as ReturnType<typeof useProgress>);

		vi.mocked(fetchResource).mockImplementation(async (_url, params) => ({
			data: options[params?.type ?? ''],
			success: true,
		}));
		vi.mocked(postResource).mockReset().mockResolvedValue({
			data: {},
			success: true,
		});
	});

	it('requires a template when a structure is selected', async () => {
		await renderForm('2');
		await selectStructure();
		await run();

		expectFieldError('wcm-ddm-template-id-select');
		expect(postResource).not.toHaveBeenCalled();
	});

	it('blocks submission with a structure error when neither field is selected', async () => {
		await renderForm('2');
		await screen.findByTestId('wcm-ddm-structure-id-select');
		await run();

		expectFieldError('wcm-ddm-structure-id-select');
		expect(postResource).not.toHaveBeenCalled();
	});

	it('submits the selected structure and template', async () => {
		await renderForm('2');
		await selectStructure();
		change('wcm-ddm-template-id-select', '30');
		await run();

		expectSubmitted({
			createContentsType: '2',
			ddmStructureId: '20',
			ddmTemplateId: '30',
			groupIds: [10],
		});
	});

	it('requires an article body in simple mode', async () => {
		await renderForm('0');
		await run();

		expectFieldError('wcm-base-article-textarea');
		expect(postResource).not.toHaveBeenCalled();
	});

	it('submits the simple article body without DDM selections', async () => {
		await renderForm('0');
		change('wcm-base-article-textarea', 'Article body');
		await run();

		expectSubmitted({
			baseArticle: 'Article body',
			createContentsType: '0',
			groupIds: [10],
		});
	});

	it.each(['wcm-title-words-input', 'wcm-total-paragraphs-input'])(
		'rejects zero in %s in dummy mode',
		async (testId) => {
			await renderForm('1');
			change(testId, '0');
			await run();

			expectFieldError(testId, 'value-must-be-greater-than-0');
			expect(postResource).not.toHaveBeenCalled();
		}
	);

	it.each(['wcm-title-words-input', 'wcm-total-paragraphs-input'])(
		'submits after clearing %s in dummy mode',
		async (testId) => {
			await renderForm('1');
			change(testId, '');
			await run();

			expectSubmitted({createContentsType: '1', groupIds: [10]});
		}
	);

	it('submits dummy mode without an article body or DDM selections', async () => {
		await renderForm('1');
		expect(screen.queryByTestId('wcm-base-article-textarea')).toBeNull();
		await run();

		expectSubmitted({createContentsType: '1', groupIds: [10]});
	});
});
