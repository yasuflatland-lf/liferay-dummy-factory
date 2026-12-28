import {expect, it} from 'vitest';

import {ENTITY_TYPES} from '../../src/main/resources/META-INF/resources/js/config/constants';
import {ENTITY_CONFIGS} from '../../src/main/resources/META-INF/resources/js/config/entities';

it('ties Documents uploads to the selected site', () => {
	const uploadedFiles = ENTITY_CONFIGS[ENTITY_TYPES.DOCUMENTS]!.fields.find(
		(field) => field.name === 'uploadedFiles'
	);

	expect(uploadedFiles?.dependsOn).toEqual({
		field: 'groupId',
		paramName: 'groupId',
	});
});
