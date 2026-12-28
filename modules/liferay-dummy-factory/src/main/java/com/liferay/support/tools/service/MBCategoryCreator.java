package com.liferay.support.tools.service;

import com.liferay.message.boards.model.MBCategory;
import com.liferay.message.boards.service.MBCategoryLocalService;
import com.liferay.portal.kernel.service.ServiceContext;
import com.liferay.support.tools.utils.ProgressCallback;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

@Component(service = MBCategoryCreator.class)
public class MBCategoryCreator {

	public BatchResult<MBCategory> create(
			long userId, long groupId, BatchSpec batchSpec, String description,
			ProgressCallback progress)
		throws Throwable {

		_companyScopedIds.group(
			_companyScopedIds.companyId(userId), "groupId", groupId);

		ServiceContext serviceContext = new ServiceContext();

		serviceContext.setScopeGroupId(groupId);
		serviceContext.setUserId(userId);

		return BatchRunner.run(
			batchSpec, NamingPolicy.DISPLAY, "message board categories",
			BatchRunner.SkipRule.NONE, progress,
			(name, index) -> _mbCategoryLocalService.addCategory(
				null, userId, 0L, name, description, serviceContext));
	}

	@Reference
	private CompanyScopedIds _companyScopedIds;

	@Reference
	private MBCategoryLocalService _mbCategoryLocalService;

}
