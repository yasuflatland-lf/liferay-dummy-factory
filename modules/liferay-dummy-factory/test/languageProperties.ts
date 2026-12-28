const escapes: Record<string, string> = {
	f: '\f',
	n: '\n',
	r: '\r',
	t: '\t',
};

function unescapeProperty(text: string): string {
	return text.replace(
		/\\(?:u([0-9a-fA-F]{4})|(.))/gs,
		(_, hex: string | undefined, character: string) => {
			if (hex) {
				return String.fromCharCode(parseInt(hex, 16));
			}

			if (character === 'u') {
				throw new Error(
					'Malformed Unicode escape in Language.properties'
				);
			}

			return escapes[character] ?? character;
		}
	);
}

export function parseLanguageProperties(content: string): Map<string, string> {
	const properties = new Map<string, string>();
	let pending = '';

	const lines = content.split(/\r\n|\r|\n/);
	for (const [index, rawLine] of lines.entries()) {
		const line = rawLine.replace(/^[ \t\f]+/, '');
		if (!pending && (!line || /^[#!]/.test(line))) {
			continue;
		}

		const trailing = line.match(/\\+$/)?.[0].length ?? 0;
		const continued = trailing % 2 === 1;
		const property = pending + (continued ? line.slice(0, -1) : line);
		if (continued && index < lines.length - 1) {
			pending = property;
			continue;
		}

		pending = '';

		const key = property.match(/^(?:\\.|[^\\=: \t\f])*/s)![0];
		const value = property
			.slice(key.length)
			.replace(/^[ \t\f]*[=:]?[ \t\f]*/, '');
		properties.set(unescapeProperty(key), unescapeProperty(value));
	}

	return properties;
}
