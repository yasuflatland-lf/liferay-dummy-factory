package com.liferay.support.tools.service.datalist;

import com.liferay.portal.kernel.dao.orm.QueryUtil;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.model.LayoutSetPrototype;
import com.liferay.portal.kernel.service.LayoutSetPrototypeLocalService;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class LayoutSetPrototypeDataListProviderTest
	extends DataListProviderTestSupport {

	@Test
	public void listsNoneThenActiveCompanyTemplates() throws Exception {
		inject(
			_provider, "_layoutSetPrototypeLocalService",
			proxy(
				LayoutSetPrototypeLocalService.class,
				(proxy, method, args) -> {
					assertEquals("search", method.getName());
					assertArrayEquals(
						new Object[] {
							10L, true, QueryUtil.ALL_POS, QueryUtil.ALL_POS, null
						},
						args);

					return List.of(
						TestModelProxyUtil.proxy(
							LayoutSetPrototype.class,
							Map.of(
								"getName", "Intranet",
								"getLayoutSetPrototypeId", 30L)));
				}));

		JSONArray options = _provider.getOptions(10L, "layout-set-prototypes");

		assertEquals(2, options.length());
		assertOption(options, 0, "none", "0");
		assertOption(options, 1, "Intranet", "30");
	}

	@Test
	public void propagatesSearchFailure() throws Exception {
		RuntimeException failure = new RuntimeException("Search failed");

		inject(
			_provider, "_layoutSetPrototypeLocalService",
			proxy(
				LayoutSetPrototypeLocalService.class,
				(proxy, method, args) -> {
					assertEquals("search", method.getName());

					throw failure;
				}));

		assertSame(
			failure,
			assertThrows(
				RuntimeException.class,
				() -> _provider.getOptions(10L, "layout-set-prototypes")));
	}

	private final LayoutSetPrototypeDataListProvider _provider =
		new LayoutSetPrototypeDataListProvider();

}
