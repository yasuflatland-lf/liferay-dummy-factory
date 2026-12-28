import {ENTITY_LABELS, EntityType} from '../config/constants';
import {useRunningEntities} from '../hooks/useRunningEntities';
import {translate} from '../utils/i18n';

interface EntitySelectorProps {
	entities: EntityType[];
	onSelect: (entityType: EntityType) => void;
	selected: EntityType;
	testId?: string;
}

function EntitySelector({
	entities,
	onSelect,
	selected,
	testId,
}: EntitySelectorProps) {
	const {runningEntities} = useRunningEntities();

	return (
		<nav
			className="menubar menubar-transparent menubar-vertical-expand-md"
			data-testid={testId}
		>
			<ul className="nav nav-nested">
				{entities.map((entityType) => (
					<li className="nav-item" key={entityType}>
						<button
							className={`btn btn-unstyled nav-link ${
								selected === entityType ? 'active' : ''
							}`}
							data-testid={`entity-selector-${entityType}`}
							onClick={() => onSelect(entityType)}
							type="button"
						>
							{translate(ENTITY_LABELS[entityType])}

							{runningEntities.has(entityType) && (
								<span className="label label-info ml-1">
									<span className="label-item label-item-expand">
										{translate('running')}
									</span>
								</span>
							)}
						</button>
					</li>
				))}
			</ul>
		</nav>
	);
}

export default EntitySelector;
