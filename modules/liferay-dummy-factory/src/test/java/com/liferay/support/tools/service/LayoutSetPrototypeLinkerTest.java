package com.liferay.support.tools.service;

import static com.liferay.support.tools.service.CreatorTestSupport.injectProxy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.LayoutSet;
import com.liferay.portal.kernel.model.User;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class LayoutSetPrototypeLinkerTest {

	@BeforeEach
	void setUp() throws Exception {
		injectProxy(
			_linker, "_sites",
			(proxy, method, args) -> {
				assertEquals("updateLayoutSetPrototypesLinks", method.getName());
				assertSame(_group, args[0]);
				_events.add("link");

				return null;
			});
		injectProxy(
			_linker, "_layoutSetLocalService",
			(proxy, method, args) -> {
				assertEquals("getLayoutSet", method.getName());
				assertEquals(20L, args[0]);

				boolean privateLayout = (boolean)args[1];

				_events.add(privateLayout ? "private" : "public");

				return TestModelProxyUtil.proxy(
					LayoutSet.class,
					Collections.singletonMap(
						"getLayoutSetPrototypeUuid",
						privateLayout ? _privateUuid : _publicUuid));
			});
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = {"  "})
	void rejectsMissingPublicUuid(String uuid) {
		_publicUuid = uuid;

		PortalException exception = assertThrows(
			PortalException.class, () -> _linker.linkSite(_group, 11L, 0L));

		assertEquals(
			"Site template 11 could not be linked to the public pages of group 20",
			exception.getMessage());
		assertEquals(List.of("link", "public"), _events);
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = {"  "})
	void rejectsMissingPrivateUuidEvenWhenPublicLinkSucceeds(String uuid) {
		_privateUuid = uuid;

		PortalException exception = assertThrows(
			PortalException.class, () -> _linker.linkSite(_group, 11L, 12L));

		assertEquals(
			"Site template 12 could not be linked to the private pages of group 20",
			exception.getMessage());
		assertEquals(List.of("link", "public", "private"), _events);
	}

	@ParameterizedTest
	@CsvSource({"11, 0, public", "0, 12, private"})
	void readsOnlyRequestedSide(long publicId, long privateId, String side)
		throws Exception {

		_linker.linkSite(_group, publicId, privateId);

		assertEquals(List.of("link", side), _events);
	}

	@Test
	void skipsBothServicesWithoutTemplates() throws Exception {
		_linker.linkSite(_group, 0L, 0L);

		assertEquals(List.of(), _events);
	}

	@Test
	void checksUserPersonalSite() {
		_privateUuid = null;

		User user = TestModelProxyUtil.proxy(
			User.class, Map.of("getGroup", _group));

		PortalException exception = assertThrows(
			PortalException.class,
			() -> _linker.linkUserPersonalSite(user, 0L, 12L));

		assertEquals(
			"Site template 12 could not be linked to the private pages of group 20",
			exception.getMessage());
		assertEquals(List.of("link", "private"), _events);
	}

	private final List<String> _events = new ArrayList<>();
	private final Group _group = TestModelProxyUtil.proxy(
		Group.class, Map.of("getGroupId", 20L));
	private final LayoutSetPrototypeLinker _linker = new LayoutSetPrototypeLinker();
	private String _privateUuid = "private-uuid";
	private String _publicUuid = "public-uuid";

}
