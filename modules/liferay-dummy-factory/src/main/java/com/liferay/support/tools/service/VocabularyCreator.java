package com.liferay.support.tools.service;

import com.liferay.asset.kernel.model.AssetVocabulary;
import com.liferay.asset.kernel.service.AssetVocabularyLocalService;
import com.liferay.portal.kernel.service.ServiceContext;
import com.liferay.support.tools.utils.ProgressCallback;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

@Component(service = VocabularyCreator.class)
public class VocabularyCreator {

	public BatchResult<AssetVocabulary> create(
			long userId, long groupId, BatchSpec batchSpec,
			ProgressCallback progress)
		throws Throwable {

		_companyScopedIds.group(
			_companyScopedIds.companyId(userId), "groupId", groupId);

		ServiceContext serviceContext = new ServiceContext();

		serviceContext.setScopeGroupId(groupId);

		return BatchRunner.run(
			batchSpec, NamingPolicy.DISPLAY, "vocabularies",
			BatchRunner.SkipRule.NONE, progress,
			(name, index) -> _assetVocabularyLocalService.addVocabulary(
				userId, groupId, name, serviceContext));
	}

	@Reference
	private AssetVocabularyLocalService _assetVocabularyLocalService;

	@Reference
	private CompanyScopedIds _companyScopedIds;

}
