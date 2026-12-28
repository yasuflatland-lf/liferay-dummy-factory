package com.liferay.support.tools.service;

import com.liferay.message.boards.model.MBCategory;
import com.liferay.message.boards.model.MBMessage;
import com.liferay.message.boards.service.MBCategoryLocalService;
import com.liferay.message.boards.service.MBMessageLocalService;
import com.liferay.portal.kernel.service.ServiceContext;
import com.liferay.portal.kernel.service.UserLocalService;
import com.liferay.support.tools.utils.ProgressCallback;

import java.util.Collections;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

@Component(service = MBThreadCreator.class)
public class MBThreadCreator {

	public BatchResult<MBMessage> create(
			long userId, MBThreadBatchSpec spec, ProgressCallback progress)
		throws Throwable {

		BatchSpec batch = spec.batch();

		GeneratedNameLimit.validate(
			"baseName",
			NamingPolicy.DISPLAY.resolve(
				batch.baseName(), batch.count() - 1),
			MBMessage.class, "subject");

		long groupId = spec.groupId();
		long categoryId = spec.categoryId();
		String body = spec.body();
		String format = spec.format();

		long companyId = _companyScopedIds.companyId(userId);

		_companyScopedIds.group(companyId, "groupId", groupId);

		if (categoryId != 0) {
			_companyScopedIds.mbCategory(companyId, "categoryId", categoryId);

			MBCategory category = _mbCategoryLocalService.getMBCategory(
				categoryId);

			if (category.getGroupId() != groupId) {
				throw new IllegalArgumentException(
					"categoryId " + categoryId + " does not belong to groupId " +
						groupId);
			}
		}

		String userName = _userLocalService.getUser(userId).getFullName();

		ServiceContext serviceContext = new ServiceContext();

		serviceContext.setScopeGroupId(groupId);
		serviceContext.setUserId(userId);

		if (!spec.tags().isEmpty()) {
			serviceContext.setAssetTagNames(spec.tags().toArray());
		}

		return BatchRunner.run(
			batch, NamingPolicy.DISPLAY, "message board threads",
			BatchRunner.SkipRule.NONE, progress,
			(name, index) -> _mbMessageLocalService.addMessage(
				null, userId, userName, groupId, categoryId, 0L, 0L, name,
				body, format, Collections.emptyList(), false, 0.0, false,
				serviceContext));
	}

	@Reference
	private CompanyScopedIds _companyScopedIds;

	@Reference
	private MBCategoryLocalService _mbCategoryLocalService;

	@Reference
	private MBMessageLocalService _mbMessageLocalService;

	@Reference
	private UserLocalService _userLocalService;

}
