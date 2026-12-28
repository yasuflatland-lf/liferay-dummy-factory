package com.liferay.support.tools.service;

import com.liferay.message.boards.constants.MBThreadConstants;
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

		BatchSpec batch = spec.batch();

		GeneratedNameLimit.validate(
			"baseName",
			_SUBJECT_PREFIX + NamingPolicy.DISPLAY.resolve(
				batch.baseName(), batch.count() - 1),
			MBMessage.class, "subject");

		_companyScopedIds.thread(
			_companyScopedIds.companyId(userId), "threadId", spec.threadId());

		String userName = _userLocalService.getUser(userId).getFullName();

		ServiceContext serviceContext = new ServiceContext();

		serviceContext.setUserId(userId);

		if (!spec.tags().isEmpty()) {
			serviceContext.setAssetTagNames(spec.tags().toArray());
		}

		return BatchRunner.run(
			batch, NamingPolicy.DISPLAY, "message board replies",
			BatchRunner.SkipRule.NONE, progress,
			(name, index) -> {
				// Liferay turns a reply to a deleted thread into a new root thread.
				MBThread thread = _mbThreadLocalService.getMBThread(
					spec.threadId());

				long groupId = thread.getGroupId();

				serviceContext.setScopeGroupId(groupId);

				String subject = _SUBJECT_PREFIX + name;
				String body = spec.fakerEnable()
					? _randomizeContentGenerator.generateRandomContents(
						spec.locale(), 3, 0, "")
					: spec.body();

				// An explicit priority would overwrite the thread's priority.
				return _mbMessageLocalService.addMessage(
					null, userId, userName, groupId, thread.getCategoryId(),
					spec.threadId(), thread.getRootMessageId(), subject, body,
					spec.format(), Collections.emptyList(), false,
					MBThreadConstants.PRIORITY_NOT_GIVEN, false, serviceContext);
			});
	}

	private static final String _SUBJECT_PREFIX = "RE: ";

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
