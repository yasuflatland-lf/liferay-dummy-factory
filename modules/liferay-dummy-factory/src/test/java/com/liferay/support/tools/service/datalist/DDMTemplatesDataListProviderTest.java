package com.liferay.support.tools.service.datalist;

import com.liferay.dynamic.data.mapping.model.DDMStructure;
import com.liferay.dynamic.data.mapping.model.DDMTemplate;
import com.liferay.dynamic.data.mapping.service.DDMStructureLocalService;
import com.liferay.dynamic.data.mapping.service.DDMTemplateLocalService;
import com.liferay.journal.model.JournalArticle;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.portal.kernel.util.PortalUtil;
import com.liferay.support.tools.service.CompanyScopedIds;
import com.liferay.support.tools.workflow.adapter.TestModelProxyUtil;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class DDMTemplatesDataListProviderTest extends DataListProviderTestSupport {

	@BeforeEach
	public void setUp() throws Exception {
		_portal = PortalUtil.getPortal();

		new PortalUtil().setPortal(
			proxy(
				Portal.class,
				(proxy, method, args) -> {
					assertEquals("getClassNameId", method.getName());
					assertArrayEquals(new Object[] {JournalArticle.class}, args);

					return 50L;
				}));

		CompanyScopedIds ids = new CompanyScopedIds();

		inject(
			ids, "_ddmStructureLocalService",
			proxy(
				DDMStructureLocalService.class,
				(proxy, method, args) -> {
					assertEquals("fetchDDMStructure", method.getName());
					long structureId = (long)args[0];

					assertTrue(structureId == 20 || structureId == 21);

					return _structure(structureId, structureId == 20 ? 10 : 11);
				}));
		inject(_provider, "_companyScopedIds", ids);
		inject(
			_provider, "_ddmStructureLocalService",
			proxy(
				DDMStructureLocalService.class,
				(proxy, method, args) -> {
					assertEquals("getClassStructures", method.getName());
					assertArrayEquals(new Object[] {10L, 50L}, args);

					return List.of(_structure(20, 10), _structure(22, 10));
				}));
	}

	@AfterEach
	public void tearDown() {
		new PortalUtil().setPortal(_portal);
	}

	@Test
	public void ownStructureListsOnlyItsTemplates() throws Exception {
		_setTemplateService();

		JSONArray options = _options(Map.of("structureId", "20"));

		assertEquals(1, options.length());
		assertOption(options, 0, "Article", "30");
	}

	@Test
	public void foreignStructureIsRejectedBeforeTemplateQuery() throws Exception {
		inject(
			_provider, "_ddmTemplateLocalService",
			proxy(DDMTemplateLocalService.class, UNEXPECTED));

		IllegalArgumentException error = assertThrows(
			IllegalArgumentException.class,
			() -> _options(Map.of("structureId", "21")));

		assertEquals(
			"structureId 21 does not belong to the caller's company",
			error.getMessage());
	}

	@Test
	public void missingStructureListsAllCompanyJournalTemplates()
		throws Exception {

		_setTemplateService();

		JSONArray options = _options(Map.of());

		assertEquals(2, options.length());
		assertOption(options, 0, "Article", "30");
		assertOption(options, 1, "Event", "32");
	}

	private JSONArray _options(Map<String, String> parameters) throws Exception {
		return _provider.getOptions(
			10L, "ddm-templates", request(parameters));
	}

	private void _setTemplateService() throws Exception {
		inject(
			_provider, "_ddmTemplateLocalService",
			proxy(
				DDMTemplateLocalService.class,
				(proxy, method, args) -> {
					assertEquals("getTemplates", method.getName());
					assertEquals(1, args.length);

					long structureId = (long)args[0];

					assertTrue(structureId == 20 || structureId == 22);

					return List.of(
						TestModelProxyUtil.proxy(
							DDMTemplate.class,
							Map.of(
								"getName", structureId == 20 ? "Article" : "Event",
								"getTemplateId", structureId + 10)));
				}));
	}

	private DDMStructure _structure(long structureId, long companyId) {
		return TestModelProxyUtil.proxy(
			DDMStructure.class,
			Map.of("getStructureId", structureId, "getCompanyId", companyId));
	}

	private Portal _portal;

	private final DDMTemplatesDataListProvider _provider =
		new DDMTemplatesDataListProvider();

}
