package com.asylo.nexa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Source guard for the P6 cutover contracts: the launcher component name, the single Activity,
 * the removed permissions and library components, the themed launcher icon and the backup
 * exclusions. Reads the source files, like
 * NearbyServiceLoggingTest, because a JVM test has no merged manifest.
 */
class ManifestContractTest {

    private val android = "http://schemas.android.com/apk/res/android"
    private val tools = "http://schemas.android.com/tools"

    private fun file(relative: String) =
        listOf(File(relative), File("app/$relative")).first { it.isFile }

    private fun parse(relative: String): Element =
        DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(file(relative)).documentElement

    private fun Element.children(tag: String): List<Element> {
        val nodes = getElementsByTagName(tag)
        return (0 until nodes.length).map { nodes.item(it) as Element }
    }

    private val manifest by lazy { parse("src/main/AndroidManifest.xml") }
    private val application by lazy { manifest.children("application").single() }

    @Test
    fun the_legacy_launcher_name_opens_main_activity() {
        val alias = manifest.children("activity-alias").single()
        assertEquals("ui.LoginScreen", alias.getAttributeNS(android, "name"))
        assertEquals(".MainActivity", alias.getAttributeNS(android, "targetActivity"))
        assertEquals("true", alias.getAttributeNS(android, "exported"))
        assertEquals("android.intent.action.MAIN", alias.children("action").single().getAttributeNS(android, "name"))
        assertEquals("android.intent.category.LAUNCHER", alias.children("category").single().getAttributeNS(android, "name"))
    }

    @Test
    fun main_activity_is_the_only_app_activity_and_is_declared_before_the_alias() {
        val activities = application.children("activity").filter { it.getAttributeNS(tools, "node") != "remove" }
        val main = activities.single()
        assertEquals(".MainActivity", main.getAttributeNS(android, "name"))
        assertEquals("true", main.getAttributeNS(android, "exported"))
        assertEquals("singleTop", main.getAttributeNS(android, "launchMode"))
        assertEquals("@style/Theme.Nexa.Splash", main.getAttributeNS(android, "theme"))
        assertEquals("adjustResize", main.getAttributeNS(android, "windowSoftInputMode"))
        assertTrue(main.children("intent-filter").isEmpty())
        val order = (0 until application.childNodes.length).map { application.childNodes.item(it) }
            .filterIsInstance<Element>().map { it.tagName to it.getAttributeNS(android, "name") }
        assertTrue(order.indexOf("activity" to ".MainActivity") < order.indexOf("activity-alias" to "ui.LoginScreen"))
    }

    @Test
    fun zxing_capture_activity_is_removed() {
        val capture = application.children("activity")
            .single { it.getAttributeNS(android, "name") == "com.journeyapps.barcodescanner.CaptureActivity" }
        assertEquals("remove", capture.getAttributeNS(tools, "node"))
    }

    @Test
    fun nearby_exposure_notification_service_is_removed() {
        val services = application.children("service")
        val wakeUp = services
            .single { it.getAttributeNS(android, "name") == "com.google.android.gms.nearby.exposurenotification.WakeUpService" }
        assertEquals("remove", wakeUp.getAttributeNS(tools, "node"))
        val kept = services.filter { it.getAttributeNS(tools, "node") != "remove" }
        assertEquals(listOf(".service.NexaMessagingService"), kept.map { it.getAttributeNS(android, "name") })
    }

    @Test
    fun application_is_dark_with_predictive_back_and_backup_rules() {
        assertEquals("@style/Theme.Nexa", application.getAttributeNS(android, "theme"))
        assertEquals("true", application.getAttributeNS(android, "enableOnBackInvokedCallback"))
        assertEquals("true", application.getAttributeNS(android, "allowBackup"))
        assertEquals("@xml/data_extraction_rules", application.getAttributeNS(android, "dataExtractionRules"))
        assertEquals("@xml/backup_rules", application.getAttributeNS(android, "fullBackupContent"))
    }

    @Test
    fun unused_media_storage_and_audio_permissions_are_gone() {
        val permissions = manifest.children("uses-permission").map { it.getAttributeNS(android, "name") }.toSet()
        listOf(
            "RECORD_AUDIO", "READ_MEDIA_IMAGES", "READ_MEDIA_VIDEO", "READ_MEDIA_AUDIO",
            "READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE",
        ).forEach { assertFalse(it, "android.permission.$it" in permissions) }
        assertTrue("android.permission.CAMERA" in permissions)
        val camera = manifest.children("uses-feature").single { it.getAttributeNS(android, "name") == "android.hardware.camera" }
        assertEquals("false", camera.getAttributeNS(android, "required"))
    }

    @Test
    fun launcher_icons_have_a_single_colour_monochrome_layer_for_themed_icons() {
        assertEquals("@mipmap/ic_launcher", application.getAttributeNS(android, "icon"))
        assertEquals("@mipmap/ic_launcher_round", application.getAttributeNS(android, "roundIcon"))
        listOf("ic_launcher", "ic_launcher_round").forEach { icon ->
            val adaptive = parse("src/main/res/mipmap-anydpi-v26/$icon.xml")
            val monochrome = adaptive.children("monochrome").single()
            assertEquals(icon, "@drawable/ic_launcher_monochrome", monochrome.getAttributeNS(android, "drawable"))
        }
        val vector = parse("src/main/res/drawable/ic_launcher_monochrome.xml")
        val colours = vector.children("path").flatMap { path ->
            listOf("fillColor", "strokeColor").map { path.getAttributeNS(android, it) }
        }.filter { it.isNotEmpty() && it != "#00000000" }.toSet()
        assertEquals(setOf("#FFFFFFFF"), colours)
    }

    @Test
    fun file_provider_shares_only_the_qr_cache_folder() {
        val paths = parse("src/main/res/xml/file_paths.xml")
        val entries = (0 until paths.childNodes.length).map { paths.childNodes.item(it) }.filterIsInstance<Element>()
        assertEquals(listOf("cache-path"), entries.map { it.tagName })
        assertEquals("images/", entries.single().getAttribute("path"))
    }

    private val excluded = setOf(
        "database/nexa_local.db",
        "database/nexa_local.db-journal",
        "database/nexa_local.db-wal",
        "database/nexa_local.db-shm",
        "sharedpref/nexa_secure_keys.xml",
        "sharedpref/nexa_ghost_identity.xml",
        "sharedpref/NexaPrefs.xml",
        "sharedpref/nexa_session.xml",
        "sharedpref/nexa_ui_prefs.xml",
    )

    private fun Element.exclusions() =
        children("exclude").map { "${it.getAttribute("domain")}/${it.getAttribute("path")}" }.toSet()

    @Test
    fun backup_up_to_api_30_leaves_out_every_nexa_file() {
        val rules = parse("src/main/res/xml/backup_rules.xml")
        assertEquals("full-backup-content", rules.tagName)
        assertTrue(rules.children("include").isEmpty())
        assertEquals(excluded, rules.exclusions())
    }

    @Test
    fun cloud_backup_and_device_transfer_leave_out_the_same_files() {
        val rules = parse("src/main/res/xml/data_extraction_rules.xml")
        listOf("cloud-backup", "device-transfer").forEach { section ->
            val element = rules.children(section).single()
            assertTrue(section, element.children("include").isEmpty())
            assertEquals(section, excluded, element.exclusions())
        }
    }
}
