package com.liferay.support.tools.it.spec

import com.liferay.support.tools.it.util.LdfResourceClient

import spock.lang.Shared

class ProgressIdSpec extends BaseLiferaySpec {

	@Shared
	private LdfResourceClient _ldf

	def setupSpec() {
		ensureBundleActive()

		_ldf = new LdfResourceClient(liferay.baseUrl)
		_ldf.login()
	}

	def cleanupSpec() {
		_ldf?.close()
	}

	def 'an invalid progress id rejects the batch before creating a user'() {
		given:
		String baseName = "progress${System.nanoTime()}"
		String lookup = "user/get-user-by-screen-name?companyId=${companyId}&screenName="

		when:
		Map response = _ldf.post(
			'/ldf/user', [count: 1, baseName: baseName], [progressId: 'bad/id'])

		then:
		assert response.success == false : "expected rejection: ${response}"
		assert response.error?.contains('progressId must match') : "unexpected error: ${response}"

		and:
		Object user = jsonwsGet(lookup + 'test')
		assert (user instanceof Map) && !user.containsKey('exception') : "test user lookup failed: ${user}"
		assert user.screenName == 'test' : "unexpected test user: ${user}"

		and:
		// The naming policy determines whether the screen name is <base>1 or <base>-1.
		for (String suffix in ['1', '-1']) {
			try {
				jsonwsGet(lookup + baseName + suffix)
				assert false : "unexpected user: ${baseName}${suffix}"
			}
			catch (IllegalStateException exception) {
				assert exception.message.contains('returned HTTP 404') : "unexpected lookup failure: ${exception}"
			}
		}
	}

	def 'progress rejects an invalid id with zero percent'() {
		when:
		Map response = _ldf.get('/ldf/progress', [progressId: 'bad/id'])

		then:
		assert response.error?.contains('progressId must match') : "unexpected error: ${response}"
		response.percent == 0
	}

	def 'progress returns zero percent without an error for an unused id'() {
		when:
		Map response = _ldf.get('/ldf/progress', [progressId: UUID.randomUUID().toString()])

		then:
		assert !response.containsKey('error') : "unexpected error: ${response}"
		response.percent == 0
	}

}
