import {useEffect, useState} from 'react';

import {
	EntityFormConfig,
	FIELD_GROUPS,
	FieldDefinition,
	MultiSiteResult,
} from '../types';
import {useFormState} from '../hooks/useFormState';
import {useProgress} from '../hooks/useProgress';
import {useRunningEntities} from '../hooks/useRunningEntities';
import {postResource} from '../utils/api';
import {parseFileNames, serializeFileNames} from '../utils/fileNames';
import {translate} from '../utils/i18n';
import {createProgressId} from '../utils/progressId';
import DynamicSelect from './DynamicSelect';
import FormField from './FormField';
import ProgressBar from './ProgressBar';
import ResultAlert from './ResultAlert';

// Locales use language IDs. Every other multiselect holds numeric IDs.

const LOCALES_DATA_SOURCE = '/ldf/data/locales';

interface EntityFormProps {
	actionResourceURLs: Record<string, string>;
	config: EntityFormConfig;
	dataResourceURL: string;
	progressResourceURL: string;
}

function EntityForm({
	actionResourceURLs,
	config,
	dataResourceURL,
	progressResourceURL,
}: EntityFormProps) {
	const {
		endSubmit,
		errors,
		setValue,
		startSubmit,
		submitting,
		validate,
		values,
	} = useFormState(config.fields);
	const [uploadsPending, setUploadsPending] = useState(false);
	const [result, setResult] = useState<{
		message: string;
		multiSite?: MultiSiteResult | null;
		type: 'success' | 'warning' | 'danger';
	} | null>(null);
	const {percent, reset, running, start} = useProgress(progressResourceURL);

	const {setRunning} = useRunningEntities();

	useEffect(() => {
		setRunning(config.entityType, submitting);

		return () => setRunning(config.entityType, false);
	}, [config.entityType, setRunning, submitting]);

	const isFieldVisible = (field: FieldDefinition): boolean => {
		if (!field.visibleWhen) {
			return true;
		}

		const controlValue = values[field.visibleWhen.field] || '';
		const allowedValues = Array.isArray(field.visibleWhen.value)
			? field.visibleWhen.value
			: [field.visibleWhen.value];

		return allowedValues.includes(String(controlValue));
	};

	const isFieldDisabled = (field: FieldDefinition): boolean => {
		if (!field.disabledWhen) {
			return false;
		}

		const controlValue = values[field.disabledWhen.field];

		return String(controlValue ?? '') === String(field.disabledWhen.value);
	};

	const requiredFields = config.fields.filter((f) => !f.advanced);
	const advancedFields = config.fields.filter((f) => f.advanced);
	const visibleAdvanced = advancedFields.filter(isFieldVisible);
	const uploadURL = actionResourceURLs['/ldf/doc/upload'] ?? '';

	const entityKey = config.entityType.toLowerCase().replace(/_/g, '-');

	const toKebab = (value: string) =>
		value.replace(/([a-z0-9])([A-Z])/g, '$1-$2').toLowerCase();

	const getFieldTestId = (field: FieldDefinition) => {
		const fieldKey = toKebab(field.name);
		const suffixByType: Record<string, string> = {
			file: 'file',
			multiselect: 'select',
			number: 'input',
			select: 'select',
			text: 'input',
			textarea: 'textarea',
			toggle: 'toggle',
		};
		const suffix = suffixByType[field.type] ?? 'input';

		return `${entityKey}-${fieldKey}-${suffix}`;
	};

	const handleSubmit = async () => {
		setResult(null);

		const visibleFields = config.fields.filter(isFieldVisible);

		if (
			!validate(visibleFields.filter((field) => !isFieldDisabled(field)))
		) {
			return;
		}

		startSubmit();

		const progressId = createProgressId();

		start(progressId);

		const actionURL = actionResourceURLs[config.actionURL];

		if (!actionURL) {
			setResult({
				message: `Missing resource URL for ${config.actionURL}`,
				type: 'danger',
			});
			endSubmit();
			reset();
			return;
		}

		const submitValues: Record<string, string | number[] | string[]> = {};

		for (const field of visibleFields) {
			const value = values[field.name];
			const isLocales = field.dataSource === LOCALES_DATA_SOURCE;

			if (field.type === 'file') {
				submitValues[field.name] = parseFileNames(value ?? '');
			}
			else if (field.type === 'multiselect' && (isLocales || value)) {
				const ids = (value ?? '').split(',').filter(Boolean);

				submitValues[field.name] = isLocales ? ids : ids.map(Number);
			}
			else if (value !== undefined) {
				submitValues[field.name] = value;
			}
		}

		const response = await postResource<
			Partial<MultiSiteResult> & {requested?: number}
		>(actionURL, submitValues, {progressId});

		endSubmit();
		reset();

		const payload = response.data;

		if (response.success || typeof payload?.requested === 'number') {
			for (const {name, type} of visibleFields) {
				if (type === 'file' && values[name]) {
					const submitted = new Set(parseFileNames(values[name]));

					setValue(name, (current) =>
						serializeFileNames(
							parseFileNames(current).filter(
								(file) => !submitted.has(file)
							)
						)
					);
				}
			}
		}

		if (payload && Array.isArray(payload.perSite)) {
			const multiSite = payload as MultiSiteResult;

			if (multiSite.ok) {
				setResult({
					message: translate('execution-completed-successfully'),
					multiSite,
					type: 'success',
				});
			}
			else if (multiSite.totalCreated > 0) {
				setResult({
					message: translate('partial-execution'),
					multiSite,
					type: 'warning',
				});
			}
			else {
				setResult({
					message: translate('execution-failed'),
					multiSite,
					type: 'danger',
				});
			}
		}
		else if (response.success) {
			setResult({
				message: translate('execution-completed-successfully'),
				type: 'success',
			});
		}
		else {
			setResult({
				message: response.error ?? translate('execution-failed'),
				type: 'danger',
			});
		}
	};

	const renderField = (field: FieldDefinition) => {
		const disabled = isFieldDisabled(field);

		if (field.dataSource) {
			const dependsOnValue = field.dependsOn
				? String(values[field.dependsOn.field] || '')
				: undefined;

			return (
				<DynamicSelect
					dataResourceURL={dataResourceURL}
					dependsOnValue={dependsOnValue}
					disabled={disabled}
					error={errors[field.name]}
					field={field}
					key={field.name + (dependsOnValue || '')}
					onChange={setValue}
					testId={getFieldTestId(field)}
					value={values[field.name] || ''}
				/>
			);
		}

		return (
			<FormField
				disabled={disabled}
				error={errors[field.name]}
				field={field}
				formValues={values}
				key={field.name}
				onChange={setValue}
				onUpdate={setValue}
				onUploadPendingChange={setUploadsPending}
				testId={getFieldTestId(field)}
				uploadURL={uploadURL}
				value={values[field.name] || ''}
			/>
		);
	};

	return (
		<div className="sheet">
			<div className="sheet-header">
				<h2>{translate(config.label)}</h2>

				{config.helpText && (
					<p className="sheet-text">{translate(config.helpText)}</p>
				)}
			</div>

			<div className="sheet-section">
				{requiredFields.filter(isFieldVisible).map(renderField)}

				{visibleAdvanced.filter((f) => !f.group).map(renderField)}

				{FIELD_GROUPS.map((group) => {
					const groupFields = visibleAdvanced.filter(
						(f) => f.group === group
					);

					if (groupFields.length === 0) {
						return null;
					}

					return (
						<div key={group}>
							<h5>{translate(`section.${group}`)}</h5>

							<hr />

							{groupFields.map(renderField)}
						</div>
					);
				})}
			</div>

			<ProgressBar
				percent={percent}
				running={running}
				testId={`${entityKey}-progress`}
			/>

			<div className="sheet-footer">
				<button
					className="btn btn-primary"
					data-testid={`${entityKey}-submit`}
					disabled={submitting || uploadsPending}
					onClick={handleSubmit}
					type="button"
				>
					{submitting ? translate('running') : translate('run')}
				</button>
			</div>

			{result && (
				<ResultAlert
					message={result.message}
					multiSite={result.multiSite}
					onDismiss={() => setResult(null)}
					testId={`${entityKey}-result`}
					type={result.type}
				/>
			)}
		</div>
	);
}

export default EntityForm;
