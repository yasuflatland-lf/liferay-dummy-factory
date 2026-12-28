import {expectTypeOf, it} from 'vitest';

import type {
	WorkflowOnErrorPolicy,
	WorkflowParameter,
} from '../../../src/main/resources/META-INF/resources/js/types/workflow';

it('allows an omitted policy or FAIL_FAST', () => {
	expectTypeOf<{}>().toExtend<WorkflowOnErrorPolicy>();
	expectTypeOf<{policy: 'FAIL_FAST'}>().toExtend<WorkflowOnErrorPolicy>();
	expectTypeOf<{policy: 'CONTINUE'}>().not.toExtend<WorkflowOnErrorPolicy>();
});

it('requires exactly one of value and from for each parameter', () => {
	expectTypeOf<{
		name: string;
		value: unknown;
	}>().toExtend<WorkflowParameter>();
	expectTypeOf<{name: string; from: string}>().toExtend<WorkflowParameter>();
	expectTypeOf<{name: string}>().not.toExtend<WorkflowParameter>();
	expectTypeOf<{
		name: string;
		value: number;
		from: string;
	}>().not.toExtend<WorkflowParameter>();
});
