package com.liferay.support.tools.service;

import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.exception.LayoutFriendlyURLException;
import com.liferay.portal.kernel.exception.LayoutNameException;
import com.liferay.portal.kernel.model.Layout;
import com.liferay.portal.kernel.model.LayoutConstants;
import com.liferay.portal.kernel.service.LayoutLocalService;
import com.liferay.portal.kernel.service.ServiceContext;
import com.liferay.support.tools.utils.ProgressCallback;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

@Component(service = LayoutCreator.class)
public class LayoutCreator {

	public BatchResult<Layout> create(
			long userId, BatchSpec batchSpec, long groupId, String type,
			boolean privateLayout, boolean hidden,
			ProgressCallback progress)
		throws Throwable {

		_companyScopedIds.group(
			_companyScopedIds.companyId(userId), "groupId", groupId);

		return BatchRunner.run(
			batchSpec, NamingPolicy.DISPLAY, "pages",
			BatchRunner.SkipRule.of(
				LayoutFriendlyURLException.class, LayoutNameException.class),
			progress,
			(name, index) -> _layoutLocalService.addLayout(
				StringPool.BLANK, userId, groupId, privateLayout,
				LayoutConstants.DEFAULT_PARENT_LAYOUT_ID, name,
				StringPool.BLANK, StringPool.BLANK, type, hidden,
				StringPool.BLANK, new ServiceContext()));
	}

	@Reference
	private CompanyScopedIds _companyScopedIds;

	@Reference
	private LayoutLocalService _layoutLocalService;

}
