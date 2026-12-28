import {
	act,
	fireEvent,
	render,
	screen,
	waitFor,
	within,
} from '@testing-library/react';
import {useState} from 'react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import type {Mock} from 'vitest';

import FileUploadArea from '../../../src/main/resources/META-INF/resources/js/components/FileUploadArea';

type MockFetch = Mock<
	(input: RequestInfo, init?: RequestInit) => Promise<Partial<Response>>
>;

const mockFetch: MockFetch = vi.fn();

beforeEach(() => {
	vi.stubGlobal('fetch', mockFetch);
	mockFetch.mockReset();
});

afterEach(() => {
	vi.unstubAllGlobals();
});

function renderComponent(
	overrides: Partial<React.ComponentProps<typeof FileUploadArea>> = {}
) {
	const props = {
		groupId: '20121',
		label: 'upload-template-files',
		onUpdate: vi.fn(),
		testId: 'file-upload',
		uploadURL: '/o/ldf/upload',
		value: '',
		...overrides,
	};

	return {...render(<FileUploadArea {...props} />), props};
}

function uploadFile(container: HTMLElement, fileName: string, content = 'x') {
	const input = container.querySelector(
		'input[type="file"]'
	) as HTMLInputElement;

	const file = new File([content], fileName, {type: 'text/plain'});

	fireEvent.change(input, {target: {files: [file]}});
}

describe('FileUploadArea i18n', () => {
	it('renders the upload-template-files label in its initial state', () => {
		renderComponent();

		const label = Liferay.Language.get('upload-template-files');
		expect(label).not.toBe('upload-template-files');
		expect(screen.queryByText(label)).not.toBeNull();
	});

	it('renders the uploading message while a file upload is in flight', async () => {
		let resolveFetch: (value: Partial<Response>) => void = () => undefined;

		mockFetch.mockImplementationOnce(
			() =>
				new Promise<Partial<Response>>((resolve) => {
					resolveFetch = resolve;
				})
		);

		const {container} = renderComponent();

		uploadFile(container, 'template.txt', 'hello');

		const uploadingText = Liferay.Language.get('uploading');
		expect(uploadingText).not.toBe('uploading');

		await waitFor(() => {
			expect(
				screen.queryByText(new RegExp(`^${uploadingText}`))
			).not.toBeNull();
		});

		expect(screen.queryByText(/template\.txt/)).not.toBeNull();

		await act(async () =>
			resolveFetch({
				json: () =>
					Promise.resolve({fileName: 'template.txt', success: true}),
				ok: true,
			} as Partial<Response>)
		);
	});

	it('renders the upload-failed message when the server returns an error', async () => {
		mockFetch.mockResolvedValueOnce({
			ok: false,
			status: 500,
		} as Partial<Response>);

		const {container} = renderComponent();

		uploadFile(container, 'broken.txt', 'fail');

		const errorNode = await waitFor(() => {
			const node = container.querySelector('li.text-danger');
			expect(node).not.toBeNull();
			return node as HTMLElement;
		});

		const errorText = errorNode.textContent ?? '';

		expect(errorText).toContain('broken.txt');
		expect(errorText).toContain('Server error: 500');
	});

	it('falls back to the upload-failed i18n string when the server response is unsuccessful without an error field', async () => {
		mockFetch.mockResolvedValueOnce({
			json: () => Promise.resolve({success: false}),
			ok: true,
		} as Partial<Response>);

		const {container} = renderComponent();

		uploadFile(container, 'noerror.txt', 'fail');

		const uploadFailedText = Liferay.Language.get('upload-failed');

		const errorNode = await waitFor(() => {
			const node = container.querySelector('li.text-danger');
			expect(node).not.toBeNull();
			return node as HTMLElement;
		});

		const errorText = errorNode.textContent ?? '';

		expect(errorText).toContain('noerror.txt');
		expect(errorText).toContain(uploadFailedText);
		expect(uploadFailedText).not.toBe('');
		expect(uploadFailedText).not.toBe('upload-failed');
	});
});

function Host({
	groupId = '11',
	initial = '',
	onPendingChange,
}: {
	groupId?: string;
	initial?: string;
	onPendingChange?: (pending: boolean) => void;
}) {
	const [value, setValue] = useState(initial);

	return (
		<FileUploadArea
			groupId={groupId}
			label="upload-template-files"
			onPendingChange={onPendingChange}
			onUpdate={setValue}
			testId="doc-uploaded-files-file"
			uploadURL="/ldf/doc/upload"
			value={value}
		/>
	);
}

function choose(...names: string[]) {
	const files = names.map((name) => new File(['text'], name));
	fireEvent.change(screen.getByTestId('doc-uploaded-files-file-input'), {
		target: {files},
	});
}

function deferredRequest() {
	const pending = Promise.withResolvers<Partial<Response>>();
	mockFetch.mockReturnValueOnce(pending.promise);
	return async (payload: object) => {
		await act(async () => pending.resolve(Response.json(payload)));
	};
}

const listId = 'doc-uploaded-files-file-uploaded-list';

describe('FileUploadArea file names', () => {
	it.each([
		[0, 'a,b.txt', 'c.pdf'],
		[1, 'c.pdf', 'a,b.txt'],
	] as const)(
		'removes file %i (%s) and keeps %s',
		async (index, removed, kept) => {
			const first = deferredRequest();
			const second = deferredRequest();
			const remove = deferredRequest();
			render(<Host />);
			choose('a,b.txt', 'c.pdf');
			await first({fileName: 'a,b.txt', success: true});
			await second({fileName: 'c.pdf', success: true});

			const list = within(screen.getByTestId(listId));
			expect(list.getAllByRole('listitem')).toHaveLength(2);
			expect(list.getByText('a,b.txt')).not.toBeNull();
			expect(list.getByText('c.pdf')).not.toBeNull();

			fireEvent.click(
				screen.getByTestId(`doc-uploaded-files-file-remove-${index}`)
			);
			const body = mockFetch.mock.calls[2][1]?.body as FormData;
			expect(body.get('cmd')).toBe('delete_temp');
			expect(body.get('fileName')).toBe(removed);
			await remove({success: true});

			const remaining = within(screen.getByTestId(listId));
			expect(remaining.getAllByRole('listitem')).toHaveLength(1);
			expect(remaining.getByText(kept)).not.toBeNull();
			expect(remaining.queryByText(removed)).toBeNull();
		}
	);
});

describe('FileUploadArea concurrent changes', () => {
	it('keeps both server names when the second upload finishes first', async () => {
		const first = deferredRequest();
		const second = deferredRequest();
		render(<Host />);
		choose('a.txt');
		choose('b.txt');
		await second({fileName: 'stored-b.txt', success: true});
		await first({fileName: 'stored-a.txt', success: true});
		const list = screen.getByTestId(listId);
		expect(list.textContent).toContain('stored-a.txt');
		expect(list.textContent).toContain('stored-b.txt');
	});

	it('remains pending until both uploads with identical source names finish', async () => {
		const first = deferredRequest();
		const second = deferredRequest();
		const pending = vi.fn();
		render(<Host onPendingChange={pending} />);
		choose('same.txt');
		choose('same.txt');
		await second({fileName: 'second.txt', success: true});
		expect(pending.mock.calls).toEqual([[true]]);
		await first({fileName: 'first.txt', success: true});
		expect(pending.mock.calls).toEqual([[true], [false]]);
	});

	it.each([true, false])(
		'reports pending until completion (success %s)',
		async (success) => {
			const finish = deferredRequest();
			const pending = vi.fn();
			render(<Host onPendingChange={pending} />);
			expect(pending).not.toHaveBeenCalled();
			choose('a.txt');
			expect(pending.mock.calls).toEqual([[true]]);
			await finish({
				error: success ? undefined : 'Rejected',
				fileName: 'stored.txt',
				success,
			});
			expect(pending.mock.calls).toEqual([[true], [false]]);
		}
	);

	it('continues a selection after a rejected file', async () => {
		const first = deferredRequest();
		const second = deferredRequest();
		const third = deferredRequest();
		render(<Host />);
		choose('a.txt', 'b.txt', 'c.txt');
		await first({fileName: 'stored-a.txt', success: true});
		await second({error: 'Rejected', success: false});
		await third({fileName: 'stored-c.txt', success: true});

		expect(mockFetch).toHaveBeenCalledTimes(3);
		expect(
			mockFetch.mock.calls.map(([, init]) => {
				const file = (init?.body as FormData).get('file') as File;
				return file.name;
			})
		).toEqual(['a.txt', 'b.txt', 'c.txt']);
		const list = screen.getByTestId(listId);
		expect(list.textContent).toContain('stored-a.txt');
		expect(list.textContent).toContain('stored-c.txt');
		expect(list.children).toHaveLength(2);
		expect(screen.queryByText('b.txt: Rejected')).not.toBeNull();
	});

	it('clears the input while the upload is pending', async () => {
		const finish = deferredRequest();
		render(<Host />);
		const input = screen.getByTestId<HTMLInputElement>(
			'doc-uploaded-files-file-input'
		);
		Object.defineProperty(input, 'value', {value: 'a.txt', writable: true});
		choose('a.txt');
		expect(mockFetch).toHaveBeenCalledOnce();
		expect(input.value).toBe('');
		await finish({fileName: 'a.txt', success: true});
	});

	it('clears pending when unmounted during an upload', async () => {
		const finish = deferredRequest();
		const pending = vi.fn();
		const {unmount} = render(<Host onPendingChange={pending} />);
		choose('a.txt', 'b.txt');
		unmount();
		expect(pending.mock.calls).toEqual([[true], [false]]);
		await finish({fileName: 'a.txt', success: true});
		expect(mockFetch).toHaveBeenCalledOnce();
		expect(pending.mock.calls).toEqual([[true], [false]]);
	});

	it('abandons the selection even after switching back to the original site', async () => {
		const finish = deferredRequest();
		mockFetch.mockResolvedValueOnce(
			Response.json({fileName: 'b.txt', success: true})
		);
		const {rerender} = render(<Host groupId="11" />);
		choose('a.txt', 'b.txt');
		rerender(<Host groupId="12" />);
		rerender(<Host groupId="11" />);
		await finish({fileName: 'a.txt', success: true});
		expect(mockFetch).toHaveBeenCalledOnce();
		expect(screen.queryByTestId(listId)).toBeNull();
	});

	it('tracks only the new site while the old upload is unresolved', async () => {
		const oldUpload = deferredRequest();
		const newUpload = deferredRequest();
		const pending = vi.fn();
		const {rerender} = render(
			<Host groupId="11" onPendingChange={pending} />
		);
		choose('old.txt');
		rerender(<Host groupId="12" onPendingChange={pending} />);
		expect(pending.mock.calls).toEqual([[true], [false]]);
		choose('new.txt');
		expect(pending.mock.calls).toEqual([[true], [false], [true]]);
		await newUpload({fileName: 'new.txt', success: true});
		expect(pending.mock.calls).toEqual([[true], [false], [true], [false]]);
		expect(screen.getByTestId(listId).textContent).toContain('new.txt');
		await oldUpload({fileName: 'old.txt', success: true});
		expect(pending).toHaveBeenCalledTimes(4);
		const list = screen.getByTestId(listId);
		expect(list.textContent).toContain('new.txt');
		expect(list.children).toHaveLength(1);
	});

	it.each([true, false])(
		'drops stale completion and stops the selection after a site change (success %s)',
		async (success) => {
			const finish = deferredRequest();
			mockFetch.mockResolvedValueOnce(
				Response.json({fileName: 'b.txt', success: true})
			);
			const {container, rerender} = render(<Host groupId="11" />);
			choose('a.txt', 'b.txt');
			expect(mockFetch).toHaveBeenCalledOnce();
			rerender(<Host groupId="12" />);
			await finish({
				error: success ? undefined : 'Rejected',
				fileName: 'stored.txt',
				success,
			});
			expect(mockFetch).toHaveBeenCalledOnce();
			expect(screen.queryByTestId(listId)).toBeNull();
			expect(container.textContent).not.toContain('Rejected');
		}
	);

	it.each([true, false])(
		'keeps both changes when removing during an upload (removal first %s)',
		async (removalFirst) => {
			const upload = deferredRequest();
			const remove = deferredRequest();
			render(<Host initial={JSON.stringify(['old.txt', 'keep.txt'])} />);
			choose('new.txt');
			fireEvent.click(
				screen.getByTestId('doc-uploaded-files-file-remove-0')
			);
			const added = {fileName: 'new.txt', success: true};
			if (removalFirst) {
				await remove({success: true});
				await upload(added);
			}
			else {
				await upload(added);
				await remove({success: true});
			}
			const list = screen.getByTestId(listId);
			expect(list.textContent).not.toContain('old.txt');
			expect(list.textContent).toContain('keep.txt');
			expect(list.textContent).toContain('new.txt');
		}
	);
});
