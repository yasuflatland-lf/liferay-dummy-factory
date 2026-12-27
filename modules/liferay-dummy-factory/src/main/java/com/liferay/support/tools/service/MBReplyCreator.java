package com.liferay.support.tools.service;

import com.liferay.message.boards.model.MBMessage;
import com.liferay.message.boards.model.MBThread;
import com.liferay.message.boards.service.MBMessageLocalService;
import com.liferay.message.boards.service.MBThreadLocalService;
import com.liferay.portal.kernel.service.ServiceContext;
import com.liferay.portal.kernel.service.UserLocalService;
import com.liferay.support.tools.utils.ProgressCallback;
import com.liferay.support.tools.utils.RandomizeContentGenerator;

import java.util.Collections;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

@Component(service = MBReplyCreator.class)
public class MBReplyCreator {

	public BatchResult<MBMessage> create(
			long userId, MBReplyBatchSpec spec, ProgressCallback progress)
		throws Throwable {

		_companyScopedIds.thread(
			_companyScopedIds.companyId(userId), "threadId", spec.threadId());

		MBThread thread = _mbThreadLocalService.getMBThread(spec.threadId());

		long groupId = thread.getGroupId();
		long categoryId = thread.getCategoryId();
		long rootMessageId = thread.getRootMessageId();

		String userName = _userLocalService.getUser(userId).getFullName();

		ServiceContext serviceContext = new ServiceContext();

		serviceContext.setScopeGroupId(groupId);
		serviceContext.setUserId(userId);

		if (!spec.tags().isEmpty()) {
			serviceContext.setAssetTagNames(spec.tags().toArray());
		}

		return BatchRunner.run(
			spec.batch(), NamingPolicy.DISPLAY, "message board replies",
			BatchRunner.SkipRule.NONE, progress,
			(name, index) -> {
				String subject = "RE: " + name;
				String body = spec.fakerEnable()
					? _randomizeContentGenerator.generateRandomContents(
						spec.locale(), 3, 0, "")
					: spec.body();

				return _mbMessageLocalService.addMessage(
					null, userId, userName, groupId, categoryId,
					spec.threadId(), rootMessageId, subject, body,
					spec.format(), Collections.emptyList(), false, 0.0,
					false, serviceContext);
			});
	}

	@Reference
	private CompanyScopedIds _companyScopedIds;

	@Reference
	private MBMessageLocalService _mbMessageLocalService;

	@Reference
	private MBThreadLocalService _mbThreadLocalService;

	@Reference
	private RandomizeContentGenerator _randomizeContentGenerator;

	@Reference
	private UserLocalService _userLocalService;

}
