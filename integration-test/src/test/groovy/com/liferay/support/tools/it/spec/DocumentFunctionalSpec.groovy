package com.liferay.support.tools.it.spec

import com.liferay.support.tools.it.util.LdfResourceClient
import com.liferay.support.tools.it.util.PlaywrightLifecycle

import com.microsoft.playwright.Locator
import com.microsoft.playwright.Page
import com.microsoft.playwright.Response
import com.microsoft.playwright.options.FilePayload
import com.microsoft.playwright.options.WaitForSelectorState

import groovy.json.JsonOutput
import groovy.json.JsonSlurper

import spock.lang.Shared
import spock.lang.Stepwise

@Stepwise
class DocumentFunctionalSpec extends BaseLiferaySpec {

	private static final String RUN_SUFFIX = String.valueOf(System.currentTimeMillis())
	private static final String BASE_DOC_NAME = "ITTestDoc${RUN_SUFFIX}"
	private static final int DOC_COUNT = 3
	private static final String PNG_BASE64 =
		'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII='

	@Shared
	PlaywrightLifecycle pw

	@Shared
	Page uploadPage

	@Shared
	LdfResourceClient ldf

	@Shared
	long guestGroupId

	@Shared
	long otherFolderId

	@Shared
	List<Long> createdFileEntryIds = []

	@Shared
	List<Long> createdFolderIds = []

	@Shared
	List<Long> createdSiteIds = []

	def setupSpec() {
		ensureBundleActive()
		pw = new PlaywrightLifecycle()
		ldf = new LdfResourceClient(liferay.baseUrl)
	}

	def cleanupSpec() {
		List<Closure> actions = createdFolderIds.reverse().collect { id ->
			{ -> jsonwsPost('dlapp/delete-folder', [folderId: id]) }
		}
		actions.addAll(createdSiteIds.collect { id ->
			{ -> jsonwsPost('group/delete-group', [groupId: id]) }
		})
		actions << { -> ldf?.close() }
		actions << { -> pw?.close() }

		cleanupAll(createdFileEntryIds, { id ->
			jsonwsPost('dlapp/delete-file-entry', [fileEntryId: id])
		}, *actions)
	}

	def 'Login to Liferay as admin'() {
		expect:
		loginAsAdmin(pw)
		ldf.login()
	}

	def 'Discover Guest site groupId'() {
		when:
		def group = jsonwsGet(
			"group/get-group/company-id/${companyId}" +
			'/group-key/Guest') as Map

		then:
		group != null
		group.groupId != null

		when:
		guestGroupId = group.groupId as Long

		then:
		guestGroupId > 0
	}

	def 'Documents are created via portlet UI'() {
		given:
		_openForm(BASE_DOC_NAME, DOC_COUNT)

		when:
		Map result = _submit()

		then:
		_assertSuccess(result, BASE_DOC_NAME, DOC_COUNT)
	}

	def 'Created documents are visible via JSONWS DLAppService'() {
		given:
		assert createdFileEntryIds.size() == DOC_COUNT : 'The UI must create the documents first'

		expect:
		_assertEntries(createdFileEntryIds, BASE_DOC_NAME, 'text/plain', 'txt')
	}

	def 'Folder options show nested paths and exclude folders from other sites'() {
		given:
		assert guestGroupId > 0 : 'Discover the Guest site first'
		String parent = "ITParent${RUN_SUFFIX}"
		String nested = "ITNested${RUN_SUFFIX}"
		String other = "ITOther${RUN_SUFFIX}"
		long parentId = _createFolder(guestGroupId, parent)
		long nestedId = _createFolder(guestGroupId, nested, parentId)

		when:
		Map site = ldf.createSite([
			count: 1, baseName: "ITDocSite${RUN_SUFFIX}", membershipType: 'open',
			active: true, manualMembership: true
		])
		site.items?.each { item ->
			if (item.groupId != null) {
				createdSiteIds << (item.groupId as Long)
			}
		}

		then:
		_assertBatch(site, 1)
		createdSiteIds.size() == 1
		createdSiteIds.first() > 0

		when:
		long otherGroupId = createdSiteIds.first()
		otherFolderId = _createFolder(otherGroupId, other)
		List otherOptions = _folderOptions(otherGroupId)
		List guestOptions = _folderOptions(guestGroupId)

		then:
		otherOptions.any { it.value == otherFolderId.toString() && it.label == other }
		guestOptions.any { it.value == parentId.toString() && it.label == parent }
		guestOptions.any { it.value == nestedId.toString() && it.label == "${parent}/${nested}" }
		!guestOptions.any { it.value == otherFolderId.toString() || it.label.contains(other) }
	}

	def 'Uploading two PNG files creates two documents'() {
		given:
		String uploadBase = "ITUpload${RUN_SUFFIX}"
		_openForm(uploadBase, 2)
		Page page = pw.page
		byte[] png = PNG_BASE64.decodeBase64()

		when:
		page.locator('[data-testid="doc-uploaded-files-file-input"]').setInputFiles([
			new FilePayload('it, template.png', 'image/png', png),
			new FilePayload('it-template.png', 'image/png', png)
		] as FilePayload[])
		page.locator('[data-testid="doc-uploaded-files-file-remove-1"]').waitFor(
			new Locator.WaitForOptions().setTimeout(30_000))
		Map uploaded = _submit()
		uploadPage = page

		then:
		_assertSuccess(uploaded, uploadBase, 2)
		_assertEntries(uploaded.items*.fileEntryId, uploadBase, 'image/png', 'png')
	}

	def 'The cleared file list lets the same form create text documents without reloading'() {
		given:
		assert uploadPage != null : 'The PNG upload feature must run first and leave the form open'
		Page page = uploadPage
		String textBase = "ITAfterUpload${RUN_SUFFIX}"

		when:
		page.locator('[data-testid="doc-uploaded-files-file-uploaded-list"]').waitFor(
			new Locator.WaitForOptions()
				.setState(WaitForSelectorState.DETACHED)
				.setTimeout(15_000))
		page.locator('[data-testid="doc-base-name-input"]').fill(textBase)
		Map plain = _submit()

		then:
		_assertSuccess(plain, textBase, 2)
		_assertEntries(plain.items*.fileEntryId, textBase, 'text/plain', 'txt')
	}

	def 'A folder from another site is rejected without creating documents'() {
		given:
		assert guestGroupId > 0 : 'Discover the Guest site first'
		assert createdSiteIds.size() == 1 : 'The folder options feature must create the other site first'
		assert otherFolderId > 0 : 'The folder options feature must create the other folder first'
		String baseName = "ITRejected${RUN_SUFFIX}"

		when:
		Map result = ldf.post('/ldf/doc', [
			count: 1, baseName: baseName, groupId: guestGroupId, folderId: otherFolderId
		])
		_recordEntries(result)

		then:
		assert result.error?.contains(
			"folderId ${otherFolderId} does not belong to groupId ${guestGroupId}") : "${result}"
		result.containsKey('success')
		result.success == false
		result.items == null || result.items == []

		when:
		List otherEntries = _folderEntries(createdSiteIds.first(), otherFolderId)
		List guestEntries = _folderEntries(guestGroupId, 0)
		List guestEntriesInOtherFolder = _folderEntries(guestGroupId, otherFolderId)

		then:
		otherEntries.isEmpty()
		!guestEntries.any { it.title.startsWith(baseName) }
		guestEntriesInOtherFolder.isEmpty()
	}

	private long _createFolder(long groupId, String name, long parentId = 0) {
		String owner = parentId ? "document-folders/${parentId}" : "sites/${groupId}"
		Map result = headlessPost(
			"/o/headless-delivery/v1.0/${owner}/document-folders",
			JsonOutput.toJson([name: name]))
		Long id = result.id as Long
		if (id != null) {
			createdFolderIds << id
		}

		assert id > 0 : "Folder creation failed: ${result}"
		Map folder = jsonwsGet("dlapp/get-folder/folder-id/${id}") as Map
		assert (folder.folderId as Long) == id
		assert (folder.groupId as Long) == groupId
		assert (folder.parentFolderId as Long) == parentId
		assert folder.name == name
		return id
	}

	private List _folderOptions(long groupId) {
		Map response = ldf.get('/ldf/data', [type: 'folders', groupId: groupId.toString()])
		assert response.error == null : "Folder lookup failed: ${response}"
		assert response.result instanceof List
		assert response.result.first().value == '0'
		return response.result
	}

	private List _folderEntries(long groupId, long folderId) {
		return jsonwsGet(
			"dlapp/get-file-entries/repository-id/${groupId}/folder-id/${folderId}") as List
	}

	private void _openForm(String baseName, int count) {
		assert guestGroupId > 0 : 'Discover the Guest site first'
		Page page = pw.page
		page.navigate(
			"${liferay.baseUrl}/group/control_panel/manage" +
			"?p_p_id=${PORTLET_ID}&p_p_lifecycle=0&p_p_state=maximized",
			new Page.NavigateOptions().setTimeout(30_000))
		page.locator('[data-testid="entity-selector-DOC"]').click()
		Locator site = page.locator('[data-testid="doc-group-id-select"]')
		site.locator("option[value=\"${guestGroupId}\"]").waitFor(
			new Locator.WaitForOptions()
				.setState(WaitForSelectorState.ATTACHED)
				.setTimeout(15_000))
		site.selectOption(guestGroupId.toString())
		page.locator('[data-testid="doc-count-input"]').fill(count.toString())
		page.locator('[data-testid="doc-base-name-input"]').fill(baseName)
	}

	private Map _submit() {
		Page page = pw.page
		Locator submit = page.locator('[data-testid="doc-submit"]:not([disabled])')
		submit.waitFor(new Locator.WaitForOptions().setTimeout(30_000))
		Response response = page.waitForResponse(
			{ Response r -> (r.url() =~ /[?&]p_p_resource_id=%2Fldf%2Fdoc(&|$)/).find() },
			new Page.WaitForResponseOptions().setTimeout(30_000),
			{ -> submit.click() })
		Map result = new JsonSlurper().parseText(response.text()) as Map
		_recordEntries(result)
		return result
	}

	private void _recordEntries(Map result) {
		result.items?.each { item ->
			if (item.fileEntryId != null) {
				createdFileEntryIds << (item.fileEntryId as Long)
			}
		}
	}

	private static void _assertBatch(Map result, int count) {
		assert result.error == null : "Batch creation failed: ${result}"
		assert result.keySet().containsAll(['success', 'count', 'requested', 'skipped', 'items'])
		assert !result.containsKey('error')
		assert result.success == true
		assert result.count == count
		assert result.requested == count
		assert result.skipped == 0
		assert result.items instanceof List
		assert result.items.size() == count
	}

	private void _assertSuccess(Map result, String baseName, int count) {
		_assertBatch(result, count)
		result.items.eachWithIndex { item, index ->
			assert (item.fileEntryId as Long) > 0
			assert item.title == "${baseName} ${index + 1}"
		}

		Locator alert = pw.page.locator('[data-testid="doc-result"].alert-success')
		alert.waitFor(new Locator.WaitForOptions().setTimeout(30_000))
		assert alert.isVisible()
	}

	private void _assertEntries(List ids, String baseName, String mimeType, String extension) {
		assert guestGroupId > 0 : 'Discover the Guest site first'
		ids.eachWithIndex { id, index ->
			Map entry = jsonwsGet("dlapp/get-file-entry/file-entry-id/${id}") as Map
			assert (entry.fileEntryId as Long) == (id as Long)
			assert (entry.groupId as Long) == guestGroupId
			assert entry.title == "${baseName} ${index + 1}"
			assert entry.mimeType == mimeType
			assert entry.extension == extension
		}
	}

}
