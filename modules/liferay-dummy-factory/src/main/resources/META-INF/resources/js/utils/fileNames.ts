export function parseFileNames(value: string): string[] {
	return value ? JSON.parse(value) : [];
}

export function serializeFileNames(names: string[]): string {
	return names.length ? JSON.stringify(names) : '';
}
