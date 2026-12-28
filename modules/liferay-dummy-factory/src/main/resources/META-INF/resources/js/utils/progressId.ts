// crypto.randomUUID exists only in secure contexts, so it is missing when the
// portal is served over plain HTTP on a host other than localhost.

export function createProgressId(): string {
	const bytes = crypto.getRandomValues(new Uint8Array(16));

	return Array.from(bytes, (byte) => byte.toString(16).padStart(2, '0')).join(
		''
	);
}
