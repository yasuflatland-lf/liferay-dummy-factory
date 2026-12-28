package com.liferay.support.tools.service;

import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.exception.DuplicateRoleException;
import com.liferay.portal.kernel.model.Role;
import com.liferay.portal.kernel.service.RoleLocalService;
import com.liferay.portal.kernel.util.LocaleUtil;
import com.liferay.support.tools.utils.ProgressCallback;

import java.util.Collections;
import java.util.Locale;
import java.util.Map;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

@Component(service = RoleCreator.class)
public class RoleCreator {

	public BatchResult<Role> create(
			long userId, BatchSpec batchSpec,
			RoleType roleType, String description,
			ProgressCallback progress)
		throws Throwable {

		int type = roleType.toLiferayConstant();

		Map<Locale, String> descriptionMap = Collections.singletonMap(
			LocaleUtil.getDefault(), description);

		return BatchRunner.run(
			batchSpec, NamingPolicy.DISPLAY, "roles",
			BatchRunner.SkipRule.of(DuplicateRoleException.class), progress,
			(name, index) -> _roleLocalService.addRole(
				StringPool.BLANK, userId, null, 0, name,
				Collections.singletonMap(LocaleUtil.getDefault(), name),
				descriptionMap, type, null, null));
	}

	@Reference
	private RoleLocalService _roleLocalService;

}
