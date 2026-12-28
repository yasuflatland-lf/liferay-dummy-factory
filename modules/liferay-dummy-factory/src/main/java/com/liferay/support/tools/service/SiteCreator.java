package com.liferay.support.tools.service;

import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.exception.DuplicateGroupException;
import com.liferay.portal.kernel.exception.GroupKeyException;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.GroupConstants;
import com.liferay.portal.kernel.service.GroupLocalService;
import com.liferay.portal.kernel.service.ServiceContext;
import com.liferay.portal.kernel.util.LocaleUtil;
import com.liferay.sites.kernel.util.Sites;
import com.liferay.support.tools.utils.ProgressCallback;

import java.util.Collections;
import java.util.Locale;
import java.util.Map;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

@Component(service = SiteCreator.class)
public class SiteCreator {

	public BatchResult<Group> create(
			long userId, long companyId, BatchSpec batchSpec,
			SiteMembershipType membershipType, long parentGroupId,
			long siteTemplateId, boolean manualMembership,
			boolean inheritContent, boolean active, String description,
			long publicLayoutSetPrototypeId, long privateLayoutSetPrototypeId,
			ProgressCallback progress)
		throws Throwable {

		if (parentGroupId != 0) {
			_companyScopedIds.group(companyId, "parentGroupId", parentGroupId);
		}

		if (siteTemplateId != 0) {
			_companyScopedIds.layoutSetPrototype(
				companyId, "siteTemplateId", siteTemplateId);
		}

		if (publicLayoutSetPrototypeId != 0) {
			_companyScopedIds.layoutSetPrototype(
				companyId, "publicLayoutSetPrototypeId",
				publicLayoutSetPrototypeId);
		}

		if (privateLayoutSetPrototypeId != 0) {
			_companyScopedIds.layoutSetPrototype(
				companyId, "privateLayoutSetPrototypeId",
				privateLayoutSetPrototypeId);
		}

		final int type = membershipType.toLiferayConstant();

		final Map<Locale, String> descriptionMap = Collections.singletonMap(
			LocaleUtil.getDefault(), description);

		final ServiceContext serviceContext = new ServiceContext();

		serviceContext.setCompanyId(companyId);
		serviceContext.setUserId(userId);

		return BatchRunner.run(
			batchSpec, NamingPolicy.DISPLAY, "sites",
			BatchRunner.SkipRule.of(
				DuplicateGroupException.class, GroupKeyException.class),
			progress,
			(name, index) -> {
				Map<Locale, String> nameMap = Collections.singletonMap(
					LocaleUtil.getDefault(), name);

				// externalReferenceCode: dummy-factory sites intentionally omit ERC (no idempotency keying).
				// typeSettings: StringPool.BLANK preserves the platform default group configuration.
				Group newGroup = _groupLocalService.addGroup(
					null, userId, parentGroupId, null, 0,
					GroupConstants.DEFAULT_LIVE_GROUP_ID, nameMap,
					descriptionMap, type, StringPool.BLANK,
					manualMembership,
					GroupConstants.DEFAULT_MEMBERSHIP_RESTRICTION,
					StringPool.BLANK, true, inheritContent, active,
					serviceContext);

				long resolvedPublicLayoutSetPrototypeId =
					(publicLayoutSetPrototypeId > 0) ?
						publicLayoutSetPrototypeId : siteTemplateId;

				boolean publicEnabled =
					resolvedPublicLayoutSetPrototypeId != 0;
				boolean privateEnabled =
					privateLayoutSetPrototypeId != 0;

				if (publicEnabled || privateEnabled) {
					_sites.updateLayoutSetPrototypesLinks(
						newGroup, resolvedPublicLayoutSetPrototypeId,
						privateLayoutSetPrototypeId, publicEnabled,
						privateEnabled);
				}

				return newGroup;
			});
	}

	@Reference
	private CompanyScopedIds _companyScopedIds;

	@Reference
	private GroupLocalService _groupLocalService;

	@Reference
	private Sites _sites;

}
