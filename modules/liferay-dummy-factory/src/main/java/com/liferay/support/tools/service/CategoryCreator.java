package com.liferay.support.tools.service;

import com.liferay.asset.kernel.model.AssetCategory;
import com.liferay.asset.kernel.service.AssetCategoryLocalService;
import com.liferay.portal.kernel.service.ServiceContext;
import com.liferay.portal.kernel.util.LocaleUtil;
import com.liferay.support.tools.utils.ProgressCallback;

import java.util.Collections;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

@Component(service = CategoryCreator.class)
public class CategoryCreator {

	public BatchResult<AssetCategory> create(
			long userId, long groupId, long vocabularyId, BatchSpec batchSpec,
			ProgressCallback progress)
		throws Throwable {

		long companyId = _companyScopedIds.companyId(userId);

		_companyScopedIds.group(companyId, "groupId", groupId);
		_companyScopedIds.vocabulary(companyId, "vocabularyId", vocabularyId);

		ServiceContext serviceContext = new ServiceContext();

		serviceContext.setScopeGroupId(groupId);

		return BatchRunner.run(
			batchSpec, NamingPolicy.DISPLAY, "categories",
			BatchRunner.SkipRule.NONE, progress,
			(name, index) -> _assetCategoryLocalService.addCategory(
				null, userId, groupId, 0L,
				Collections.singletonMap(LocaleUtil.getDefault(), name),
				Collections.emptyMap(), vocabularyId, false, new String[0],
				serviceContext));
	}

	@Reference
	private AssetCategoryLocalService _assetCategoryLocalService;

	@Reference
	private CompanyScopedIds _companyScopedIds;

}
