package com.liferay.support.tools.service;

import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.LayoutSet;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.service.LayoutSetLocalService;
import com.liferay.sites.kernel.util.Sites;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

@Component(service = LayoutSetPrototypeLinker.class)
public class LayoutSetPrototypeLinker {

	public void linkUserPersonalSite(
			User user, long publicLayoutSetPrototypeId,
			long privateLayoutSetPrototypeId)
		throws Exception {

		linkSite(
			user.getGroup(), publicLayoutSetPrototypeId,
			privateLayoutSetPrototypeId);
	}

	public void linkSite(
			Group group, long publicLayoutSetPrototypeId,
			long privateLayoutSetPrototypeId)
		throws Exception {

		if ((publicLayoutSetPrototypeId == 0) &&
			(privateLayoutSetPrototypeId == 0)) {

			return;
		}

		boolean publicEnabled = publicLayoutSetPrototypeId != 0;
		boolean privateEnabled = privateLayoutSetPrototypeId != 0;

		_sites.updateLayoutSetPrototypesLinks(
			group, publicLayoutSetPrototypeId, privateLayoutSetPrototypeId,
			publicEnabled, privateEnabled);

		// Liferay ignores a template deleted after the ID check.
		if (publicEnabled) {
			_checkLink(group.getGroupId(), false, publicLayoutSetPrototypeId);
		}

		if (privateEnabled) {
			_checkLink(group.getGroupId(), true, privateLayoutSetPrototypeId);
		}
	}

	private void _checkLink(
			long groupId, boolean privateLayout, long layoutSetPrototypeId)
		throws PortalException {

		LayoutSet layoutSet = _layoutSetLocalService.getLayoutSet(
			groupId, privateLayout);

		String uuid = layoutSet.getLayoutSetPrototypeUuid();

		if ((uuid == null) || uuid.isBlank()) {
			throw new PortalException(
				"Site template " + layoutSetPrototypeId +
					" could not be linked to the " +
						(privateLayout ? "private" : "public") +
							" pages of group " + groupId);
		}
	}

	@Reference
	private LayoutSetLocalService _layoutSetLocalService;

	@Reference
	private Sites _sites;

}
