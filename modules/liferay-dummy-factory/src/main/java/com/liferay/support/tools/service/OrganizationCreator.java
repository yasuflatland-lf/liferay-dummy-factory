package com.liferay.support.tools.service;

import com.liferay.portal.kernel.exception.DuplicateOrganizationException;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.model.Organization;
import com.liferay.portal.kernel.service.OrganizationLocalService;
import com.liferay.support.tools.utils.ProgressCallback;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

@Component(service = OrganizationCreator.class)
public class OrganizationCreator {

	public BatchResult<Organization> create(
			long userId, BatchSpec batchSpec,
			long parentOrganizationId, boolean site,
			ProgressCallback progress)
		throws Throwable {

		if (parentOrganizationId != 0) {
			_companyScopedIds.organization(
				_companyScopedIds.companyId(userId), "parentOrganizationId",
				parentOrganizationId);
		}

		return BatchRunner.run(
			batchSpec, NamingPolicy.DISPLAY, "organizations",
			BatchRunner.SkipRule.of(DuplicateOrganizationException.class),
			progress,
			(name, index) -> {
				Organization organization =
					_organizationLocalService.addOrganization(
						userId, parentOrganizationId, name, site);

				// Liferay substitutes the root when the parent was deleted.
				if (organization.getParentOrganizationId() != parentOrganizationId) {
					throw new PortalException(
						"parentOrganizationId " + parentOrganizationId +
							" no longer exists");
				}

				return organization;
			});
	}

	@Reference
	private CompanyScopedIds _companyScopedIds;

	@Reference
	private OrganizationLocalService _organizationLocalService;

}
