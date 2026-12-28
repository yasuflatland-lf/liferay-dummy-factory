package com.liferay.support.tools.service;

import com.liferay.portal.kernel.exception.UserScreenNameException;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.Organization;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.model.UserConstants;
import com.liferay.portal.kernel.service.GroupLocalService;
import com.liferay.portal.kernel.service.OrganizationLocalService;
import com.liferay.portal.kernel.service.ServiceContext;
import com.liferay.portal.kernel.service.UserGroupRoleLocalService;
import com.liferay.portal.kernel.service.UserLocalService;
import com.liferay.portal.kernel.util.LocaleUtil;
import com.liferay.support.tools.utils.BatchTransaction;
import com.liferay.support.tools.utils.CommonUtil;
import com.liferay.support.tools.utils.ProgressCallback;
import com.liferay.support.tools.utils.ScreenNameSanitizer;

import java.util.Calendar;
import java.util.Locale;
import java.util.concurrent.Callable;

import net.datafaker.Faker;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

@Component(service = UserCreator.class)
public class UserCreator {

	public BatchResult<User> create(
			long creatorUserId, long companyId, UserBatchSpec spec,
			ProgressCallback progress)
		throws Throwable {

		for (long id : spec.organizationIds()) {
			_companyScopedIds.organization(companyId, "organizationIds", id);
		}

		for (long id : spec.roleIds()) {
			_companyScopedIds.role(companyId, "roleIds", id);
		}

		for (long id : spec.siteRoleIds()) {
			_companyScopedIds.role(companyId, "siteRoleIds", id);
		}

		for (long id : spec.orgRoleIds()) {
			_companyScopedIds.role(companyId, "orgRoleIds", id);
		}

		for (long id : spec.userGroupIds()) {
			_companyScopedIds.userGroup(companyId, "userGroupIds", id);
		}

		for (long id : spec.groupIds()) {
			_companyScopedIds.group(companyId, "groupIds", id);
		}

		if (spec.publicLayoutSetPrototypeId() != 0) {
			_companyScopedIds.layoutSetPrototype(
				companyId, "publicLayoutSetPrototypeId",
				spec.publicLayoutSetPrototypeId());
		}

		if (spec.privateLayoutSetPrototypeId() != 0) {
			_companyScopedIds.layoutSetPrototype(
				companyId, "privateLayoutSetPrototypeId",
				spec.privateLayoutSetPrototypeId());
		}

		BatchSpec batchSpec = spec.batch();
		String baseName = batchSpec.baseName();

		if (!spec.fakerEnable()) {
			String normalizedBaseName = baseName.toLowerCase(Locale.ROOT);

			if (!normalizedBaseName.matches("^[a-z0-9._-]+$")) {
				throw new IllegalArgumentException(
					"Invalid baseName '" + baseName +
						"': must contain only lowercase letters, digits, " +
							"'.', '_', or '-'");
			}

			if (baseName.startsWith(".") || baseName.contains("..")) {
				throw new IllegalArgumentException(
					"Invalid baseName '" + baseName +
						"': must not start with a dot or contain consecutive dots");
			}

			batchSpec = new BatchSpec(batchSpec.count(), normalizedBaseName);
		}

		Faker faker = spec.fakerEnable() ?
			_commonUtil.createFaker(spec.locale()) : null;
		UserTransaction transaction = new UserTransaction();

		return BatchRunner.run(
			batchSpec, NamingPolicy.IDENTIFIER, "users",
			BatchRunner.SkipRule.of(UserScreenNameException.MustNotBeDuplicate.class),
			progress,
			(name, index) -> {
				if (!spec.fakerEnable()) {
					return _addUser(
						creatorUserId, companyId, spec, name, baseName,
						String.valueOf(index + 1));
				}

				String firstName = faker.name().firstName();
				String lastName = faker.name().lastName();
				String screenName = ScreenNameSanitizer.sanitize(
					(firstName + "." + lastName + (index + 1)).toLowerCase(
						Locale.ROOT));

				transaction._screenName = screenName;

				return _addUser(
					creatorUserId, companyId, spec, screenName, firstName,
					lastName);
			},
			transaction);
	}

	private void _addMembershipsAndRoles(User user, UserBatchSpec spec)
		throws Exception {

		long[] siteRoleIds = spec.siteRoleIds();
		long[] orgRoleIds = spec.orgRoleIds();

		if ((siteRoleIds.length > 0) || (orgRoleIds.length > 0)) {
			for (long orgId : spec.organizationIds()) {
				Organization org = _organizationLocalService.getOrganization(
					orgId);

				Group group = org.getGroup();
				long groupId = org.getGroupId();

				if ((siteRoleIds.length > 0) && (group != null) &&
					group.isSite() && (groupId > 0)) {

					_userGroupRoleLocalService.addUserGroupRoles(
						user.getUserId(), groupId, siteRoleIds);
				}

				if ((orgRoleIds.length > 0) && (groupId > 0)) {
					_userGroupRoleLocalService.addUserGroupRoles(
						user.getUserId(), groupId, orgRoleIds);
				}
			}
		}

		for (long groupId : spec.groupIds()) {
			_groupLocalService.addUserGroup(user.getUserId(), groupId);
		}

		if (siteRoleIds.length > 0) {
			for (long groupId : spec.groupIds()) {
				Group group = _groupLocalService.fetchGroup(groupId);

				if ((group != null) && group.isSite()) {
					_userGroupRoleLocalService.addUserGroupRoles(
						user.getUserId(), groupId, siteRoleIds);
				}
			}
		}
	}

	private User _addUser(
			long creatorUserId, long companyId, UserBatchSpec spec,
			String screenName, String firstName, String lastName)
		throws Exception {

		String emailAddress = spec.emailDomain().toEmailAddress(screenName);

		ServiceContext serviceContext = new ServiceContext();

		serviceContext.setCompanyId(companyId);
		serviceContext.setUserId(creatorUserId);

		User user = _userLocalService.addUserWithWorkflow(
			creatorUserId, companyId, false, spec.password(), spec.password(),
			false, screenName, emailAddress, LocaleUtil.getDefault(), firstName,
			"", lastName, 0L, 0L, spec.male(), Calendar.JANUARY, 1, 1970,
			spec.jobTitle(), UserConstants.TYPE_REGULAR, new long[0],
			spec.organizationIds(), spec.roleIds(), spec.userGroupIds(), false,
			serviceContext);

		_addMembershipsAndRoles(user, spec);

		if (spec.generatePersonalSiteLayouts()) {
			_userLayoutInitializer.init(user);
			_layoutSetPrototypeLinker.linkUserPersonalSite(
				user, spec.publicLayoutSetPrototypeId(),
				spec.privateLayoutSetPrototypeId());
		}

		return user;
	}

	@Reference
	private CommonUtil _commonUtil;

	@Reference
	private CompanyScopedIds _companyScopedIds;

	@Reference
	private GroupLocalService _groupLocalService;

	@Reference
	private LayoutSetPrototypeLinker _layoutSetPrototypeLinker;

	@Reference
	private OrganizationLocalService _organizationLocalService;

	@Reference
	private UserGroupRoleLocalService _userGroupRoleLocalService;

	@Reference
	private UserLayoutInitializer _userLayoutInitializer;

	@Reference
	private UserLocalService _userLocalService;

	// Commit can fail after the factory returns.
	private static class UserTransaction
		implements BatchRunner.TransactionBoundary {

		@Override
		public <T> T run(Callable<T> callable) throws Throwable {
			_screenName = null;

			try {
				return BatchTransaction.run(callable);
			}
			catch (UserScreenNameException.MustNotBeDuplicate e) {
				throw e;
			}
			catch (Exception e) {
				if (_screenName == null) {
					throw e;
				}

				throw new Exception(
					"generated screen name '" + _screenName + "': " + e, e);
			}
		}

		private String _screenName;

	}

}
