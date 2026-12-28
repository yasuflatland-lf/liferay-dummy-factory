package com.liferay.support.tools.it.spec

import com.liferay.support.tools.it.util.LdfResourceClient
import com.liferay.support.tools.it.util.PlaywrightLifecycle

import com.microsoft.playwright.Locator
import com.microsoft.playwright.Page
import com.microsoft.playwright.Response

import groovy.json.JsonOutput
import groovy.json.JsonSlurper

import spock.lang.Shared
import spock.lang.Stepwise

/**
 * Contract: each iteration of a batch create runs in its own transaction.
 * An iteration-2 duplicate is induced by pre-creating "BASE 2" via the
 * headless API; the spec then asserts that iterations 1 and 3 survive
 * independently of iteration 2's skip.
 */
@Stepwise
class TransactionalBatchFailureSpec extends BaseLiferaySpec {

	private static final String RUN_SUFFIX = String.valueOf(System.currentTimeMillis())
	private static final String BASE_ORG_NAME = "TxBatchOrg${RUN_SUFFIX}"
	private static final int ORG_COUNT = 3

	@Shared
	PlaywrightLifecycle pw

	@Shared
	Long preExistingOrgId

	@Shared
	List<Long> createdOrganizationIds = []

	def setupSpec() {
		ensureBundleActive()
		pw = new PlaywrightLifecycle()
	}

	def cleanupSpec() {
		def ids = createdOrganizationIds.toList()

		if (preExistingOrgId != null) {
			ids << preExistingOrgId
		}

		cleanupAll(ids, { id ->
			jsonwsPost('organization/delete-organization', ['organizationId': id])
		}, { -> pw?.close() })
	}

	def 'Login to Liferay as admin'() {
		expect:
		loginAsAdmin(pw)
	}

	def 'Pre-create the organization that will collide with iteration 2'() {
		given:
		String collidingName = "${BASE_ORG_NAME} 2"

		when: 'pre-create an organization matching iteration 2 of the batch'
		def orgResult = headlessPost(
			'/o/headless-admin-user/v1.0/organizations',
			JsonOutput.toJson([name: collidingName])
		)
		preExistingOrgId = orgResult.id as Long

		then:
		preExistingOrgId != null
		(orgResult.name as String) == collidingName
	}

	def 'Batch of 3 organizations runs through a mid-batch collision'() {
		given:
		assert preExistingOrgId : 'The preceding feature must create the collision'
		Page page = pw.page

		when: 'navigate to the dummy factory portlet'
		page.navigate(
			"${liferay.baseUrl}/group/control_panel/manage" +
			"?p_p_id=${PORTLET_ID}" +
			'&p_p_lifecycle=0' +
			'&p_p_state=maximized'
		)
		page.waitForLoadState()

		and: 'wait for the form to render'
		page.locator('[data-testid="org-count-input"]').waitFor(
			new Locator.WaitForOptions().setTimeout(15_000)
		)

		and: 'fill in the organization batch form'
		page.locator('[data-testid="org-count-input"]').fill("${ORG_COUNT}")
		page.locator('[data-testid="org-base-name-input"]').fill(BASE_ORG_NAME)

		and: 'submit the batch'
		Response response = page.waitForResponse(
			{ Response r -> r.url().contains('p_p_resource_id=%2Fldf%2Forg') },
			new Page.WaitForResponseOptions().setTimeout(30_000),
			{ -> page.locator('[data-testid="org-submit"]').click() })
		Map result = new JsonSlurper().parseText(response.text()) as Map

		result.items?.each { item ->
			if (item.organizationId != null) {
				createdOrganizationIds << (item.organizationId as Long)
			}
		}

		then: 'the response reports the batch outcome'
		result.containsKey('success')
		result.containsKey('count')
		result.containsKey('requested')
		result.containsKey('skipped')
		result.containsKey('items')
		result.containsKey('error')
		result.success == false
		result.count == 2
		result.requested == ORG_COUNT
		result.skipped == 1
		result.error instanceof String
		!result.error.isBlank()
		result.items*.name == [1, 3].collect { "${BASE_ORG_NAME} ${it}" as String }
		createdOrganizationIds.size() == 2
		!createdOrganizationIds.contains(preExistingOrgId)

		and: 'partial rollback yields an alert-danger (iteration 2 collides)'
		page.locator('[data-testid="org-result"].alert-danger').waitFor(
			new Locator.WaitForOptions().setTimeout(30_000)
		)
	}

	def 'Iteration 1 committed independently of iteration 2 rollback'() {
		given:
		assert preExistingOrgId && createdOrganizationIds.size() == 2 :
			'The preceding features must create all three organizations'
		List<String> names = (1..ORG_COUNT).collect { "${BASE_ORG_NAME} ${it}" as String }

		when: 'query organizations via JSONWS'
		def orgs = jsonwsGet(
			"organization/get-organizations/company-id/${companyId}" +
			'/parent-organization-id/0/start/-1/end/-1') as List

		then:
		orgs != null

		when:
		def matchingItems = orgs.findAll { it.name in names }.sort { it.name }

		then: 'the two committed rows surround the original collision'
		matchingItems*.name == names
		matchingItems.collect { it.organizationId as Long } ==
			[createdOrganizationIds[0], preExistingOrgId, createdOrganizationIds[1]]
	}

	def 'Repeating the batch reports all three organizations as skipped'() {
		given:
		assert preExistingOrgId && createdOrganizationIds.size() == 2 :
			'The preceding features must create all three organizations'
		def ldf = new LdfResourceClient(liferay.baseUrl)
		ldf.login()

		when:
		Map response = ldf.post('/ldf/org', [
			count: ORG_COUNT, baseName: BASE_ORG_NAME,
			parentOrganizationId: 0, site: false
		])
		response.items?.each { item ->
			if (item.organizationId != null) {
				createdOrganizationIds << (item.organizationId as Long)
			}
		}

		then:
		response.containsKey('success')
		response.containsKey('count')
		response.containsKey('requested')
		response.containsKey('skipped')
		response.containsKey('items')
		response.containsKey('error')
		response.success == false
		response.count == 0
		response.requested == 3
		response.skipped == 3
		response.items == []
		response.error.startsWith('Created 0 of 3 organizations; 3 skipped (last: ')

		cleanup:
		ldf?.close()
	}

}
