package com.liferay.support.tools.service;

import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.service.GroupLocalService;

import java.util.ArrayList;
import java.util.List;

record UserRoleTargets(List<Long> siteRoleGroupIds, List<Long> orgRoleGroupIds) {

	static UserRoleTargets resolve(
			GroupLocalService groupLocalService, long companyId, UserBatchSpec spec)
		throws PortalException {

		boolean siteRoles = spec.siteRoleIds().length > 0;
		boolean orgRoles = spec.orgRoleIds().length > 0;

		if (!siteRoles && !orgRoles) {
			return new UserRoleTargets(List.of(), List.of());
		}

		if (orgRoles && (spec.organizationIds().length == 0)) {
			throw new IllegalArgumentException(
				"orgRoleIds requires organizationIds");
		}

		List<Long> siteRoleGroupIds = new ArrayList<>();
		List<Long> orgRoleGroupIds = new ArrayList<>();

		for (long organizationId : spec.organizationIds()) {
			Group group = groupLocalService.getOrganizationGroup(
				companyId, organizationId);

			if (siteRoles && group.isSite()) {
				siteRoleGroupIds.add(group.getGroupId());
			}

			if (orgRoles) {
				orgRoleGroupIds.add(group.getGroupId());
			}
		}

		if (siteRoles) {
			for (long groupId : spec.groupIds()) {
				Group group = groupLocalService.getGroup(groupId);

				if (group.isSite()) {
					siteRoleGroupIds.add(groupId);
				}
			}

			if (siteRoleGroupIds.isEmpty()) {
				throw new IllegalArgumentException(
					"siteRoleIds requires a site in groupIds or an organization " +
						"with a site in organizationIds");
			}
		}

		return new UserRoleTargets(siteRoleGroupIds, orgRoleGroupIds);
	}

}
