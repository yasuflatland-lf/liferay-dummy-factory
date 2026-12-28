import {createContext, useCallback, useContext, useMemo, useState} from 'react';

interface RunningEntities {
	runningEntities: ReadonlySet<string>;
	setRunning: (entityType: string, running: boolean) => void;
}

export const RunningEntitiesContext = createContext<RunningEntities>({
	runningEntities: new Set<string>(),
	setRunning: () => {},
});

export function useRunningEntitiesState() {
	const [runningEntities, setRunningEntities] = useState(
		() => new Set<string>()
	);

	const setRunning = useCallback((entityType: string, running: boolean) => {
		setRunningEntities((current) => {
			if (current.has(entityType) === running) {
				return current;
			}

			const next = new Set(current);

			if (running) {
				next.add(entityType);
			}
			else {
				next.delete(entityType);
			}

			return next;
		});
	}, []);

	return useMemo(
		() => ({runningEntities, setRunning}),
		[runningEntities, setRunning]
	);
}

export function useRunningEntities() {
	return useContext(RunningEntitiesContext);
}
