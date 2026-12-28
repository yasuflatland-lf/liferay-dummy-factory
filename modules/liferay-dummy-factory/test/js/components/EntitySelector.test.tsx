import {render, screen} from '@testing-library/react';
import {expect, it, vi} from 'vitest';

import EntitySelector from '../../../src/main/resources/META-INF/resources/js/components/EntitySelector';
import {ENTITY_TYPES} from '../../../src/main/resources/META-INF/resources/js/config/constants';

it('translates the Workflow JSON button label', () => {
	const key = 'workflow-json';
	const text = 'Translated workflow label';
	const get = vi
		.spyOn(Liferay.Language, 'get')
		.mockImplementation((name) => (name === key ? text : name));

	try {
		render(
			<EntitySelector
				entities={[ENTITY_TYPES.WORKFLOW_JSON]}
				onSelect={vi.fn()}
				selected={ENTITY_TYPES.WORKFLOW_JSON}
			/>
		);

		expect(text).not.toBe(key);
		expect(screen.getByRole('button').textContent).toBe(text);
	}
	finally {
		get.mockRestore();
	}
});
