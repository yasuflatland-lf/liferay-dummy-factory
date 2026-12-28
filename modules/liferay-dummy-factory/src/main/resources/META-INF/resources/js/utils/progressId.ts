// crypto.randomUUID is undefined on plain HTTP hosts.

export function createProgressId(): string {
	const bytes = crypto.getRandomValues(new Uint8Array(16));

	return Array.from(bytes, (byte) => byte.toString(16).padStart(2, '0')).join(
		''
	);
}
