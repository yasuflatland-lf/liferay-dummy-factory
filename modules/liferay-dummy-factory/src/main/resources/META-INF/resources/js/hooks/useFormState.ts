import {useCallback, useReducer} from 'react';

import {FieldDefinition} from '../types';
import {validateForm} from '../utils/validation';

interface FormState {
	errors: Record<string, string>;
	submitting: boolean;
	values: Record<string, string>;
}

type FieldValue = string | ((current: string) => string);

type FormAction =
	| {
			dependents: FieldDefinition[];
			field: string;
			type: 'SET_VALUE';
			value: FieldValue;
	  }
	| {errors: Record<string, string>; type: 'SET_ERRORS'}
	| {type: 'START_SUBMIT'}
	| {type: 'END_SUBMIT'};

function getDependents(
	fields: FieldDefinition[],
	parentName: string
): FieldDefinition[] {
	const names = new Set([parentName]);

	// Iterating a Set also visits names added during the loop, which makes the
	// lookup transitive and safe for cycles.

	for (const current of names) {
		for (const {dependsOn, name} of fields) {
			if (dependsOn?.field === current) {
				names.add(name);
			}
		}
	}

	names.delete(parentName);

	return fields.filter(({name}) => names.has(name));
}

function formReducer(state: FormState, action: FormAction): FormState {
	switch (action.type) {
		case 'SET_VALUE': {
			const current = state.values[action.field];
			const value =
				typeof action.value === 'function'
					? action.value(current ?? '')
					: action.value;

			if (current === value) {
				return state;
			}

			const errors = {...state.errors, [action.field]: ''};
			const values = {...state.values, [action.field]: value};

			for (const {defaultValue, name} of action.dependents) {
				delete errors[name];

				if (defaultValue === undefined) {
					delete values[name];
				}
				else {
					values[name] = String(defaultValue);
				}
			}

			return {...state, errors, values};
		}
		case 'SET_ERRORS':
			return {...state, errors: action.errors};
		case 'START_SUBMIT':
			return {...state, submitting: true};
		case 'END_SUBMIT':
			return {...state, submitting: false};
		default:
			return state;
	}
}

export function useFormState(fields: FieldDefinition[]) {
	const initialValues: Record<string, string> = {};

	for (const field of fields) {
		if (field.defaultValue !== undefined) {
			initialValues[field.name] = String(field.defaultValue);
		}
	}

	const [state, dispatch] = useReducer(formReducer, {
		errors: {},
		submitting: false,
		values: initialValues,
	});

	const setValue = useCallback(
		(field: string, value: FieldValue) => {
			const dependents = getDependents(fields, field);

			dispatch({dependents, field, type: 'SET_VALUE', value});
		},
		[fields]
	);

	const validate = useCallback(
		(visibleFields?: FieldDefinition[]): boolean => {
			const fieldsToValidate = visibleFields || fields;
			const errors = validateForm(state.values, fieldsToValidate);

			dispatch({errors, type: 'SET_ERRORS'});

			return Object.keys(errors).length === 0;
		},
		[fields, state.values]
	);

	const startSubmit = useCallback(() => {
		dispatch({type: 'START_SUBMIT'});
	}, []);

	const endSubmit = useCallback(() => {
		dispatch({type: 'END_SUBMIT'});
	}, []);

	return {
		...state,
		endSubmit,
		setValue,
		startSubmit,
		validate,
	};
}
