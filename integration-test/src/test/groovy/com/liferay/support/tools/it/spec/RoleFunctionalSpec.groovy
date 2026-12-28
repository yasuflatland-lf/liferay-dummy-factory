package com.liferay.support.tools.it.spec

import com.liferay.support.tools.it.util.PlaywrightLifecycle

import com.microsoft.playwright.Locator
import com.microsoft.playwright.Page
import com.microsoft.playwright.Response

import groovy.json.JsonSlurper

import spock.lang.Shared
import spock.lang.Stepwise

@Stepwise
class RoleFunctionalSpec extends BaseLiferaySpec {

	private static final String BASE_ROLE_NAME = 'ITTestRole'
	private static final int ROLE_COUNT = 3

	@Shared
	PlaywrightLifecycle pw

	@Shared
	List<Long> createdRoleIds = []

	def setupSpec() {
		ensureBundleActive()
		pw = new PlaywrightLifecycle()
	}

	def cleanupSpec() {
		cleanupAll(createdRoleIds, { id ->
			jsonwsPost('role/delete-role', ['roleId': id])
		}, { -> pw?.close() })
	}

	def 'Login to Liferay as admin'() {
		expect:
		loginAsAdmin(pw)
	}

	def 'Roles are created via portlet UI'() {
		given:
		Page page = pw.page

		when: 'navigate to portlet'
		page.navigate(
			"${liferay.baseUrl}/group/control_panel/manage" +
			"?p_p_id=${PORTLET_ID}" +
			'&p_p_lifecycle=0' +
			'&p_p_state=maximized'
		)
		page.waitForLoadState()

		and: 'select Roles entity type'
		page.locator('[data-testid="entity-selector-ROLES"]').click()
		page.locator('[data-testid="roles-count-input"]').waitFor(
			new Locator.WaitForOptions().setTimeout(15_000)
		)

		and: 'fill in the role form'
		page.locator('[data-testid="roles-count-input"]').fill("${ROLE_COUNT}")
		page.locator('[data-testid="roles-base-name-input"]').fill(BASE_ROLE_NAME)

		and: 'click Run button'
		Response response = page.waitForResponse(
			{ Response r -> r.url().contains('p_p_resource_id=%2Fldf%2Frole') },
			new Page.WaitForResponseOptions().setTimeout(30_000),
			{ -> page.locator('[data-testid="roles-submit"]').click() })
		Map result = new JsonSlurper().parseText(response.text()) as Map

		result.items?.each { item ->
			if (item.roleId != null) {
				createdRoleIds << (item.roleId as Long)
			}
		}

		then: 'the response reports the batch outcome'
		assert result.error == null : "Role creation failed: ${result}"
		result.containsKey('success')
		result.containsKey('count')
		result.containsKey('requested')
		result.containsKey('skipped')
		result.containsKey('items')
		!result.containsKey('error')
		result.success == true
		result.count == ROLE_COUNT
		result.requested == ROLE_COUNT
		result.skipped == 0
		result.items.size() == ROLE_COUNT
		createdRoleIds.size() == ROLE_COUNT

		and: 'success alert appears'
		page.locator('[data-testid="roles-result"].alert-success').waitFor(
			new Locator.WaitForOptions().setTimeout(30_000)
		)
		page.locator('[data-testid="roles-result"].alert-success').isVisible()
	}

	def 'Created roles are visible via JSONWS RoleService'() {
		given:
		assert createdRoleIds.size() == ROLE_COUNT : 'The UI must create the roles first'

		when: 'look up each expected role by name'
		def roles = (1..ROLE_COUNT).collect { i ->
			jsonwsGet(
				"role/get-role/company-id/${companyId}" +
				"/name/${BASE_ROLE_NAME}%20${i}") as Map
		}

		then: 'all created roles exist with expected names'
		roles.every { it?.roleId != null }
		roles.collect { it.roleId as Long } == createdRoleIds
		roles.collect { it.name as String } ==
			(1..ROLE_COUNT).collect { "${BASE_ROLE_NAME} ${it}" as String }
	}

	def 'Test roles are cleaned up via JSONWS RoleService'() {
		given:
		assert createdRoleIds.size() == ROLE_COUNT : 'The UI must create the roles first'

		when:
		createdRoleIds.toList().each { id ->
			jsonwsPost('role/delete-role', ['roleId': id])
			createdRoleIds.removeElement(id)
		}

		and: 'look up each role again'
		def stillPresent = (1..ROLE_COUNT).findAll { i ->
			try {
				def r = jsonwsGet(
					"role/get-role/company-id/${companyId}" +
					"/name/${BASE_ROLE_NAME}%20${i}") as Map

				return r?.roleId != null
			}
			catch (IllegalStateException ignored) {
				return false
			}
		}

		then: 'none of the test roles remain'
		stillPresent.isEmpty()
	}

}
