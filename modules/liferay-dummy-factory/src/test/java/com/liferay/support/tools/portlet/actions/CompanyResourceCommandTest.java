package com.liferay.support.tools.portlet.actions;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.liferay.portal.kernel.security.auth.PrincipalException;
import com.liferay.portal.kernel.security.permission.PermissionChecker;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

import java.util.Map;

import org.junit.jupiter.api.Test;

class CompanyResourceCommandTest {

	@Test
	void nonOmniadminIsRejected() {
		PermissionChecker permissionChecker = _permissionChecker(false);

		assertThrows(
			PrincipalException.MustBeOmniadmin.class,
			() -> CompanyResourceCommand.requireOmniadmin(permissionChecker));
	}

	@Test
	void omniadminPasses() {
		PermissionChecker permissionChecker = _permissionChecker(true);

		assertDoesNotThrow(
			() -> CompanyResourceCommand.requireOmniadmin(permissionChecker));
	}

	private PermissionChecker _permissionChecker(boolean omniadmin) {
		return TestModelProxyUtil.proxy(
			PermissionChecker.class, Map.of("isOmniadmin", omniadmin));
	}

}
