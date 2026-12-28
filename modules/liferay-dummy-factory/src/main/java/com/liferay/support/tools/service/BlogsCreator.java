package com.liferay.support.tools.service;

import com.liferay.blogs.model.BlogsEntry;
import com.liferay.blogs.service.BlogsEntryLocalService;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.service.ServiceContext;
import com.liferay.support.tools.utils.ProgressCallback;

import java.util.Date;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

@Component(service = BlogsCreator.class)
public class BlogsCreator {

	public BatchResult<BlogsEntry> create(
			long userId, BlogsBatchSpec spec, ProgressCallback progress)
		throws Throwable {

		_companyScopedIds.group(
			_companyScopedIds.companyId(userId), "groupId", spec.groupId());

		ServiceContext serviceContext = new ServiceContext();

		serviceContext.setScopeGroupId(spec.groupId());
		serviceContext.setUserId(userId);

		Date displayDate = new Date();

		return BatchRunner.run(
			spec.batch(), NamingPolicy.DISPLAY, "blog entries",
			BatchRunner.SkipRule.of(Exception.class), progress,
			(name, index) -> _blogsEntryLocalService.addEntry(
				userId, name, spec.subtitle(), spec.description(),
				spec.content(), displayDate, spec.allowPingbacks(),
				spec.allowTrackbacks(), spec.trackbackURLs(),
				StringPool.BLANK, null, null, serviceContext));
	}

	@Reference
	private BlogsEntryLocalService _blogsEntryLocalService;

	@Reference
	private CompanyScopedIds _companyScopedIds;

}
