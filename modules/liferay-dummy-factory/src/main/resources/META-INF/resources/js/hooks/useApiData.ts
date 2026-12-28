import {useEffect, useState} from 'react';

import {SelectOption} from '../types';
import {fetchResource} from '../utils/api';

interface UseApiDataResult {
	data: SelectOption[];
	error: string | null;
	loading: boolean;
}

const idleState: UseApiDataResult = {data: [], error: null, loading: false};

export function useApiData(
	resourceURL: string | undefined,
	dataSource: string | undefined,
	extraParams?: Record<string, string>,
	enabled = true
): UseApiDataResult {
	const [state, setState] = useState(idleState);

	const canFetch = enabled && !!resourceURL && !!dataSource;
	const extraParamsKey = extraParams ? JSON.stringify(extraParams) : '';

	useEffect(() => {
		if (!canFetch) {
			setState(idleState);

			return;
		}

		let ignore = false;

		setState({data: [], error: null, loading: true});

		const params: Record<string, string> = {
			type: dataSource.split('/').pop() || '',
			...(extraParams || {}),
		};

		fetchResource<SelectOption[]>(resourceURL, params).then((result) => {
			if (!ignore) {
				setState(
					result.success
						? {data: result.data, error: null, loading: false}
						: {data: [], error: result.error, loading: false}
				);
			}
		});

		return () => {
			ignore = true;
		};
	}, [resourceURL, dataSource, extraParamsKey, canFetch]);

	return canFetch ? state : idleState;
}
