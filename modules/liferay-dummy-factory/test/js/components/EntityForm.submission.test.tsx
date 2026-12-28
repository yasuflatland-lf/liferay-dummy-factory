import {
	act,
	fireEvent,
	render,
	screen,
	waitFor,
	within,
} from '@testing-library/react';
import {afterEach, describe, expect, it, vi} from 'vitest';

import EntityForm from '../../../src/main/resources/META-INF/resources/js/components/EntityForm';
import {
	ENTITY_TYPES,
	EntityType,
} from '../../../src/main/resources/META-INF/resources/js/config/constants';
import {getEntityConfig} from '../../../src/main/resources/META-INF/resources/js/config/entities';

const options: Record<string, string[]> = {
	'ddm-structures': ['31'],
	'ddm-templates': ['41'],
	'folders': ['0'],
	'locales': ['en_US', 'ja_JP'],
	'mb-threads': ['51'],
	'roles': ['61', '62'],
	'sites': ['11', '12'],
};

afterEach(() => {
	vi.unstubAllGlobals();
});

function translated(key: string) {
	const text = Liferay.Language.get(key);
	expect(text).not.toBe(key);
	return text;
}

function change(id: string, value: string) {
	fireEvent.change(screen.getByTestId(id), {target: {value}});
}

async function select(id: string, ...values: string[]) {
	const field = await screen.findByTestId<HTMLSelectElement>(id);
	expect(field.disabled).toBe(false);
	for (const option of field.options) {
		option.selected = values.includes(option.value);
	}
	fireEvent.change(field);
	expect(Array.from(field.selectedOptions, (option) => option.value)).toEqual(
		values
	);
}

function renderForm(type: EntityType) {
	const config = getEntityConfig(type)!;
	const key = type.toLowerCase().replace(/_/g, '-');
	const posts: URLSearchParams[] = [];
	const polls: URLSearchParams[] = [];
	const action = vi.fn(async () => Response.json({success: true}));
	const upload = vi.fn(async (file: File) =>
		Response.json({fileName: file.name, success: true})
	);

	vi.stubGlobal('fetch', async (input: string, init: RequestInit) => {
		const url = new URL(input, window.location.origin);
		switch (url.pathname) {
			case '/ldf/data':
				return Response.json(
					(options[url.searchParams.get('type')!] ?? []).map(
						(value) => ({label: value, value})
					)
				);
			case '/ldf/progress':
				polls.push(url.searchParams);
				return Response.json({percent: 25});
			case '/ldf/doc/upload':
				return upload((init.body as FormData).get('file') as File);
			case config.actionURL:
				if (init.method === 'POST') {
					posts.push(new URLSearchParams(String(init.body)));
					return action();
				}
		}
		throw new Error('Unexpected request ' + input);
	});

	render(
		<EntityForm
			actionResourceURLs={{
				[config.actionURL]: config.actionURL,
				'/ldf/doc/upload': '/ldf/doc/upload',
			}}
			config={config}
			dataResourceURL="/ldf/data"
			progressResourceURL="/ldf/progress?resource=1"
		/>
	);

	change(key + '-count-input', '1');
	change(key + '-base-name-input', 'Example');
	const button = screen.getByTestId<HTMLButtonElement>(key + '-submit');
	return {
		action,
		button,
		data(index = 0) {
			return JSON.parse(posts[index].get('data')!);
		},
		polls,
		posts,
		result: () => screen.findByTestId(key + '-result'),
		submit: () => fireEvent.click(button),
		upload,
	};
}

async function reply(body: string) {
	const form = renderForm(ENTITY_TYPES.MB_REPLY);
	await select('mb-reply-thread-id-select', '51');
	change('mb-reply-body-textarea', body);
	return form;
}

async function webContent() {
	const form = renderForm(ENTITY_TYPES.WCM);
	change('wcm-base-article-textarea', 'Article body');
	await select('wcm-group-ids-select', '11', '12');
	return form;
}

async function structuredContent() {
	const form = await webContent();
	await select('wcm-create-contents-type-select', '2');
	await select('wcm-ddm-structure-id-select', '31');
	await select('wcm-ddm-template-id-select', '41');
	return form;
}

describe('EntityForm submission', () => {
	it('omits an untouched visible field without a default', async () => {
		const form = renderForm(ENTITY_TYPES.BLOGS);
		await select('blogs-group-id-select', '11');
		await screen.findByTestId('blogs-user-id-select');
		form.submit();
		await form.result();
		expect(form.data()).not.toHaveProperty('userId');
		expect(form.data().subtitle).toBe('');
	});

	it.each(['', 'Saved draft'])(
		'posts the disabled body "%s" when generating replies',
		async (body) => {
			const form = await reply(body);
			fireEvent.click(screen.getByTestId('mb-reply-faker-enable-toggle'));
			expect(
				screen.getByTestId<HTMLTextAreaElement>(
					'mb-reply-body-textarea'
				).disabled
			).toBe(true);
			form.submit();
			expect(form.posts).toHaveLength(1);
			expect(form.data()).toMatchObject({body, fakerEnable: 'true'});
			await form.result();
		}
	);

	it('requires an empty reply body to be filled when generation is off', async () => {
		const form = await reply('');
		form.submit();
		expect(
			screen.getByTestId('mb-reply-body-textarea').closest('.form-group')
				?.textContent
		).toContain(translated('this-field-is-required'));
		expect(form.posts).toHaveLength(0);
	});

	it('omits both hidden ids after switching back to simple content', async () => {
		const form = await structuredContent();
		await select('wcm-create-contents-type-select', '0');
		form.submit();
		await form.result();
		expect.soft(form.data()).not.toHaveProperty('ddmStructureId');
		expect(form.data()).not.toHaveProperty('ddmTemplateId');
	});

	it('sends both ids in structure and template mode', async () => {
		const form = await structuredContent();
		form.submit();
		await form.result();
		expect(form.data()).toMatchObject({
			createContentsType: '2',
			ddmStructureId: '31',
			ddmTemplateId: '41',
			locales: [],
		});
	});

	it('sends arrays of language ids and numeric site ids', async () => {
		const form = await webContent();
		await select('wcm-locales-select', 'en_US', 'ja_JP');
		form.submit();
		await form.result();
		expect(form.data()).toMatchObject({
			groupIds: [11, 12],
			locales: ['en_US', 'ja_JP'],
		});
	});

	it('sends numeric role ids and leaves empty multiselects empty', async () => {
		const form = renderForm(ENTITY_TYPES.USERS);
		await select('users-role-ids-select', '61', '62');
		form.submit();
		await form.result();
		expect(form.data()).toMatchObject({roleIds: [61, 62], groupIds: ''});
	});

	it.each([
		[1, 'warning', 'partial-execution'],
		[0, 'danger', 'execution-failed'],
	] as const)(
		'shows both site results when %i articles were created',
		async (created, severity, key) => {
			const form = await webContent();
			form.action.mockResolvedValueOnce(
				Response.json({
					error: 'Batch failed',
					ok: false,
					perSite: [
						{
							created,
							failed: 1 - created,
							groupId: 11,
							siteName: 'East',
						},
						{
							created: 0,
							error: 'Denied',
							failed: 1,
							groupId: 12,
							siteName: 'West',
						},
					],
					totalCreated: created,
					totalRequested: 2,
				})
			);
			form.submit();
			const alert = await form.result();
			expect(alert.classList.contains('alert-' + severity)).toBe(true);
			expect(alert.textContent).toContain(translated(key));
			const rows = within(alert).getAllByRole('listitem');
			expect(rows).toHaveLength(2);
			expect(rows[0].textContent).toContain('East: ' + created + '/1');
			expect(rows[1].textContent).toContain('West: 0/1');
			expect(rows[1].textContent).toContain('Denied');
		}
	);

	it.each([false, true])(
		'rejects zero count and leaves no result (prior success %s)',
		async (priorSuccess) => {
			const form = await webContent();
			if (priorSuccess) {
				form.submit();
				expect(
					(await form.result()).classList.contains('alert-success')
				).toBe(true);
			}
			change('wcm-count-input', '0');
			form.submit();
			expect(
				screen.getByTestId('wcm-count-input').closest('.form-group')
					?.textContent
			).toContain(translated('value-must-be-greater-than-0'));
			expect(form.posts).toHaveLength(priorSuccess ? 1 : 0);
			expect(screen.queryByTestId('wcm-result')).toBeNull();
		}
	);

	it('uses a fresh matching progressId for each POST and poll', async () => {
		const form = await webContent();
		const ids = [];
		for (let index = 0; index < 2; index++) {
			const batch = Promise.withResolvers<Response>();
			form.action.mockReturnValueOnce(batch.promise);
			const firstPoll = form.polls.length;
			form.submit();
			await waitFor(
				() => expect(form.polls.length).toBeGreaterThan(firstPoll),
				{timeout: 2000}
			);
			const id = form.posts[index].get('progressId');
			expect.soft(id ?? '').toMatch(/^[A-Za-z0-9_-]{1,64}$/);
			expect.soft(form.polls[firstPoll].get('progressId')).toBe(id);
			ids.push(id);
			await act(async () =>
				batch.resolve(Response.json({success: true}))
			);
			await form.result();
		}
		expect(ids[0]).not.toBe(ids[1]);
	});
});

const listId = 'doc-uploaded-files-file-uploaded-list';

function chooseFiles(...names: string[]) {
	fireEvent.change(screen.getByTestId('doc-uploaded-files-file-input'), {
		target: {files: names.map((name) => new File(['text'], name))},
	});
}

async function documents() {
	const form = renderForm(ENTITY_TYPES.DOCUMENTS);
	await select('doc-group-id-select', '11');
	return form;
}

async function withTemplate() {
	const form = await documents();
	chooseFiles('old.txt');
	expect((await screen.findByTestId(listId)).textContent).toContain(
		'old.txt'
	);
	return form;
}

describe('document submissions', () => {
	it.each([
		['success', {success: true}],
		[
			'partial failure',
			{success: false, requested: 2, count: 1, error: 'Incomplete'},
		],
	] as const)(
		'drops consumed files after %s and excludes them from the next POST',
		async (_, response) => {
			const form = await withTemplate();
			change('doc-count-input', '2');
			form.action.mockResolvedValueOnce(Response.json(response));
			form.submit();
			await form.result();
			expect(form.data().uploadedFiles).toEqual(['old.txt']);
			expect.soft(screen.queryByTestId(listId)).toBeNull();
			form.submit();
			await form.result();
			expect(form.data(1).uploadedFiles).toEqual([]);
		}
	);

	it('posts both file names intact and drops both after success', async () => {
		const form = await documents();
		chooseFiles('a,b.txt', 'c.pdf');
		await waitFor(() =>
			expect(screen.getByTestId(listId).textContent).toContain('c.pdf')
		);
		form.submit();
		await form.result();
		expect(form.data().uploadedFiles).toEqual(['a,b.txt', 'c.pdf']);
		expect(screen.queryByTestId(listId)).toBeNull();
	});

	it('keeps files on a plain error', async () => {
		const form = await withTemplate();
		form.action.mockResolvedValueOnce(
			Response.json({success: false, error: 'Rejected'})
		);
		form.submit();
		expect((await form.result()).textContent).toContain('Rejected');
		expect(screen.getByTestId(listId).textContent).toContain('old.txt');
	});

	it('keeps only files added while the batch was running', async () => {
		const form = await withTemplate();
		const batch = Promise.withResolvers<Response>();
		form.action.mockReturnValueOnce(batch.promise);
		form.submit();
		expect(form.data().uploadedFiles).toEqual(['old.txt']);
		chooseFiles('new.txt');
		await waitFor(() =>
			expect(screen.getByTestId(listId).textContent).toContain('new.txt')
		);
		await act(async () => batch.resolve(Response.json({success: true})));
		await form.result();
		expect(screen.getByTestId(listId).textContent).toContain('new.txt');
		expect(screen.getByTestId(listId).textContent).not.toContain('old.txt');
	});

	it.each([true, false])(
		'blocks submit only during upload (success %s)',
		async (success) => {
			const form = await documents();
			const pending = Promise.withResolvers<Response>();
			form.upload.mockReturnValueOnce(pending.promise);
			expect(form.button.disabled).toBe(false);
			chooseFiles('file.txt');
			expect.soft(form.button.disabled).toBe(true);
			await act(async () =>
				pending.resolve(Response.json({fileName: 'file.txt', success}))
			);
			expect(form.button.disabled).toBe(false);
		}
	);

	it('enables submit on a new site before the old upload settles', async () => {
		const form = await documents();
		const pending = Promise.withResolvers<Response>();
		form.upload.mockReturnValueOnce(pending.promise);
		chooseFiles('file.txt');
		expect(form.button.disabled).toBe(true);
		await select('doc-group-id-select', '12');
		expect(form.button.disabled).toBe(false);
	});

	it('discards a late upload after the selected site changes', async () => {
		const form = await documents();
		const pending = Promise.withResolvers<Response>();
		form.upload.mockReturnValueOnce(pending.promise);
		chooseFiles('file.txt');
		expect(form.upload).toHaveBeenCalledOnce();
		await select('doc-group-id-select', '12');
		await act(async () =>
			pending.resolve(
				Response.json({fileName: 'file.txt', success: true})
			)
		);
		expect(screen.queryByTestId(listId)).toBeNull();
	});
});
