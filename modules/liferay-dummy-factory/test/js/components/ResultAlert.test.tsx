import {render, screen} from '@testing-library/react';
import {describe, expect, it} from 'vitest';

import ResultAlert from '../../../src/main/resources/META-INF/resources/js/components/ResultAlert';

function i18n(key: string): string {
	const text = Liferay.Language.get(key);

	expect(text).not.toBe(key);
	expect(text.length).toBeGreaterThan(0);

	return text;
}

const noop = () => undefined;

describe('ResultAlert i18n', () => {
	it('renders the success i18n message when type is success', () => {
		const successText = i18n('execution-completed-successfully');

		render(
			<ResultAlert
				message={successText}
				onDismiss={noop}
				type="success"
			/>
		);

		expect(screen.queryByText(successText)).not.toBeNull();
	});

	it('renders the failed i18n message when type is danger', () => {
		const failedText = i18n('execution-failed');

		render(
			<ResultAlert message={failedText} onDismiss={noop} type="danger" />
		);

		expect(screen.queryByText(failedText)).not.toBeNull();
	});

	it('renders the partial execution i18n message when type is warning', () => {
		const partialText = i18n('partial-execution');

		render(
			<ResultAlert
				message={partialText}
				onDismiss={noop}
				type="warning"
			/>
		);

		expect(screen.queryByText(partialText)).not.toBeNull();
	});
});

it('shows the partial execution message together with the site breakdown', () => {
	const message = i18n('partial-execution');
	render(
		<ResultAlert
			message={message}
			multiSite={{
				ok: false,
				perSite: [
					{created: 1, failed: 1, groupId: 11, siteName: 'East'},
				],
				totalCreated: 1,
				totalRequested: 2,
			}}
			onDismiss={noop}
			type="warning"
		/>
	);
	const alert = screen.getByRole('alert');
	expect(alert.textContent).toContain(message);
	expect(alert.textContent).toContain(i18n('per-site-results'));
	expect(screen.getByRole('listitem').textContent).toContain('East: 1/2');
});
