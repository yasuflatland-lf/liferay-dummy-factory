package com.liferay.support.tools.service;

import com.liferay.portal.kernel.model.Company;
import com.liferay.portal.kernel.service.CompanyLocalService;
import com.liferay.portal.kernel.service.ServiceContext;
import com.liferay.portal.kernel.service.ServiceContextThreadLocal;
import com.liferay.support.tools.utils.BatchTransaction;
import com.liferay.support.tools.utils.ProgressCallback;

import java.util.ArrayList;
import java.util.List;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

@Component(service = CompanyCreator.class)
public class CompanyCreator {

	public CompanyCreator() {
	}

	CompanyCreator(CompanyLocalService companyLocalService) {
		_companyLocalService = companyLocalService;
	}

	public BatchResult<Company> create(
			int count, String webId, String virtualHostname, String mx,
			int maxUsers, boolean active, ProgressCallback progress)
		throws Throwable {

		List<Company> companies = new ArrayList<>(count);

		for (int i = 0; i < count; i++) {
			String numberedWebId = NamingPolicy.HOST_PREFIX.resolve(webId, i);
			String numberedHostname = NamingPolicy.HOST_PREFIX.resolve(
				virtualHostname, i);
			String numberedMx = NamingPolicy.HOST_PREFIX.resolve(mx, i);

			// Layout indexing during addCompany renders pages with the thread's
			// ServiceContext response, which a CMS fragment redirects. An empty
			// context makes Liferay use a dummy response.
			ServiceContextThreadLocal.pushServiceContext(new ServiceContext());

			try {
				companies.add(
					BatchTransaction.run(
						() -> _companyLocalService.addCompany(
							null, numberedWebId, numberedHostname,
							numberedMx, maxUsers, active, false, null, null,
							null, null, null, null)));
			}
			finally {
				ServiceContextThreadLocal.popServiceContext();
			}

			progress.onProgress(i + 1, count);
		}

		return BatchResult.success(count, companies, 0);
	}

	@Reference
	private CompanyLocalService _companyLocalService;

}
