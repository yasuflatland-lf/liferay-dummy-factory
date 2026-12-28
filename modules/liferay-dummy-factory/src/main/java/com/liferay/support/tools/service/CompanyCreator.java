package com.liferay.support.tools.service;

import com.liferay.portal.kernel.model.Company;
import com.liferay.portal.kernel.model.VirtualHost;
import com.liferay.portal.kernel.service.CompanyLocalService;
import com.liferay.portal.kernel.service.ServiceContext;
import com.liferay.portal.kernel.service.ServiceContextThreadLocal;
import com.liferay.support.tools.utils.BatchTransaction;
import com.liferay.support.tools.utils.ProgressCallback;

import java.util.concurrent.Callable;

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

		BatchSpec batchSpec = new BatchSpec(count, webId);

		_validateWhitespace("webId", webId);
		_validateWhitespace("virtualHostname", virtualHostname);
		_validateWhitespace("mx", mx);

		int lastIndex = count - 1;

		GeneratedNameLimit.validate(
			"webId", NamingPolicy.HOST_PREFIX.resolve(webId, lastIndex),
			Company.class, "webId");
		GeneratedNameLimit.validate(
			"virtualHostname",
			NamingPolicy.HOST_PREFIX.resolve(virtualHostname, lastIndex),
			VirtualHost.class, "hostname");
		GeneratedNameLimit.validate(
			"mx", NamingPolicy.HOST_PREFIX.resolve(mx, lastIndex),
			Company.class, "mx");

		return BatchRunner.run(
			batchSpec, NamingPolicy.HOST_PREFIX, "companies",
			BatchRunner.SkipRule.NONE, progress,
			(name, index) -> _companyLocalService.addCompany(
				null, name,
				NamingPolicy.HOST_PREFIX.resolve(virtualHostname, index),
				NamingPolicy.HOST_PREFIX.resolve(mx, index), maxUsers, active,
				false, null, null, null, null, null, null),
			CompanyCreator::_runWithEmptyServiceContext);
	}

	private static <T> T _runWithEmptyServiceContext(Callable<T> callable)
		throws Throwable {

		// Layout indexing during addCompany renders pages with the thread's
		// ServiceContext response, which a CMS fragment redirects. An empty
		// context makes Liferay use a dummy response. The push wraps the whole
		// transaction because Liferay indexes at commit.
		ServiceContextThreadLocal.pushServiceContext(new ServiceContext());

		try {
			return BatchTransaction.run(callable);
		}
		finally {
			ServiceContextThreadLocal.popServiceContext();
		}
	}

	private static void _validateWhitespace(String field, String value) {
		if (!value.equals(value.strip())) {
			throw new IllegalArgumentException(
				field + " must not have leading or trailing whitespace");
		}
	}

	@Reference
	private CompanyLocalService _companyLocalService;

}
