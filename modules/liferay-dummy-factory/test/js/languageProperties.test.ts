import {describe, expect, it} from 'vitest';

import {parseLanguageProperties} from '../languageProperties';

describe('Java properties parsing', () => {
	it('absorbs the reply subject into the preceding continued property', () => {
		const properties = parseLanguageProperties(
			'base-page-name=Base Page Name\\\nbase-reply-subject=Base Reply Subject'
		);

		expect.soft(properties.has('base-reply-subject')).toBe(false);
		expect(properties.get('base-page-name')).toBe(
			'Base Page Namebase-reply-subject=Base Reply Subject'
		);
	});

	it('decodes a reply subject that resolves to its own key', () => {
		const properties = parseLanguageProperties(
			'base-reply-subject=\\u0062ase-reply-subject'
		);

		expect(properties.get('base-reply-subject')).toBe('base-reply-subject');
	});

	it('strips leading whitespace on continued lines', () => {
		const properties = parseLanguageProperties(
			'key=one\\\r\n \t\ftwo\\\r  three'
		);

		expect(properties.get('key')).toBe('onetwothree');
	});

	it('ends a continuation on a blank line', () => {
		expect(parseLanguageProperties('a=x\\\n\nb=y')).toEqual(
			new Map([
				['a', 'x'],
				['b', 'y'],
			])
		);
	});

	it('ends a continuation at the final newline', () => {
		expect(parseLanguageProperties('last=v\\\n')).toEqual(
			new Map([['last', 'v']])
		);
	});

	it('keeps one literal backslash and continues after three', () => {
		const properties = parseLanguageProperties('key=one\\\\\\\ntwo');

		expect(properties.get('key')).toBe('one\\two');
	});

	it('keeps a literal backslash and ends the line after an even pair', () => {
		const properties = parseLanguageProperties('a=one\\\\\nb=two');

		expect(properties.get('a')).toBe('one\\');
		expect(properties.get('b')).toBe('two');
	});

	it.each(['#', '!'])('keeps %s at the start of a continuation', (marker) => {
		const properties = parseLanguageProperties(`key=one\\\n ${marker}two`);

		expect(properties.get('key')).toBe(`one${marker}two`);
	});

	it.each(['#', '!'])(
		'skips a %s comment after an empty continuation',
		(marker) => {
			const properties = parseLanguageProperties(`\\\n${marker}c\nx=1`);

			expect(properties).toEqual(new Map([['x', '1']]));
		}
	);

	it.each(['#', '!'])('ends a %s comment even with a backslash', (marker) => {
		const properties = parseLanguageProperties(
			`${marker}comment\\\nkey=value`
		);

		expect(properties).toEqual(new Map([['key', 'value']]));
	});

	it('drops a trailing backslash at end of file', () => {
		expect(parseLanguageProperties('key=value\\').get('key')).toBe('value');
	});

	it('decodes Unicode escapes in keys and values', () => {
		const properties = parseLanguageProperties('\\u006Bey=\\u65E5\\u672C');

		expect(properties.get('key')).toBe('日本');
	});

	it('decodes tab, newline, carriage return and form feed', () => {
		const properties = parseLanguageProperties('key=\\t\\n\\r\\f');

		expect(properties.get('key')).toBe('\t\n\r\f');
	});

	it('allows escaped equals signs, colons and spaces in keys', () => {
		const properties = parseLanguageProperties('a\\=b\\:c\\ d=value');

		expect(properties.get('a=b:c d')).toBe('value');
	});

	it('drops the backslash before an unrecognized escape', () => {
		expect(parseLanguageProperties('key=\\x').get('key')).toBe('x');
	});

	it.each(['key=\\u123', '\\u12G4=value'])(
		'throws on malformed Unicode in %s',
		(content) => {
			expect(() => parseLanguageProperties(content)).toThrow();
		}
	);

	it.each(['=', ':', ' ', '\t', '\f', ' \t= \f', '\t :  '])(
		'separates the key and value with %j',
		(separator) => {
			const properties = parseLanguageProperties(`key${separator}value`);

			expect(properties.get('key')).toBe('value');
		}
	);

	it('assigns an empty value to a key without a separator', () => {
		expect(parseLanguageProperties('key').get('key')).toBe('');
	});

	it.each(['\n', '\r\n', '\r'])(
		'skips blank lines and indented comments with %j line endings',
		(ending) => {
			const content = [
				'',
				' \t\f',
				'  #ignored=one',
				'a=first',
				'\t!ignored=two',
				'b=second',
			].join(ending);

			expect(parseLanguageProperties(content)).toEqual(
				new Map([
					['a', 'first'],
					['b', 'second'],
				])
			);
		}
	);

	it('preserves trailing whitespace in values', () => {
		const properties = parseLanguageProperties('key=value \t\f\n');

		expect(properties.get('key')).toBe('value \t\f');
	});

	it('preserves equals signs inside values', () => {
		expect(parseLanguageProperties('key=a=b=c').get('key')).toBe('a=b=c');
	});

	it('keeps the last value for a duplicate key', () => {
		const properties = parseLanguageProperties('key=first\nkey=second');

		expect(properties.get('key')).toBe('second');
	});
});

describe('Liferay.Language.get', () => {
	it('decodes the em dash in partial-execution', () => {
		const key = 'partial-execution';
		const text = Liferay.Language.get(key);

		expect(text).not.toBe(key);
		expect(text).toContain('\u2014');
	});
});
