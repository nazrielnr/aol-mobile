package com.aol.moneytracker.domain.notification

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationSourceRegistryTest {

    @Test
    fun `recognises allowlisted packages`() {
        assertTrue(NotificationSourceRegistry.isSupported("com.bca"))
        assertTrue(NotificationSourceRegistry.isSupported("id.dana"))
        assertTrue(NotificationSourceRegistry.isSupported("com.gojek.gopay"))
        assertEquals("ovo", NotificationSourceRegistry.find("ovo.id")?.key)
    }

    @Test
    fun `rejects unsupported packages`() {
        assertFalse(NotificationSourceRegistry.isSupported("com.example.fake.bank"))
        assertFalse(NotificationSourceRegistry.isSupported(""))
        assertFalse(NotificationSourceRegistry.isSupported(null))
    }

    @Test
    fun `normalises case and surrounding whitespace`() {
        assertNotNull(NotificationSourceRegistry.find("  COM.BCA  "))
        assertEquals("bca", NotificationSourceRegistry.find("  COM.BCA  ")?.key)
    }

    @Test
    fun `registry keys and packages are unique and non-blank`() {
        val keys = NotificationSourceRegistry.all.map { it.key }
        assertEquals(keys.size, keys.toSet().size)

        NotificationSourceRegistry.all.forEach { source ->
            assertTrue(source.key.isNotBlank())
            assertTrue(source.displayName.isNotBlank())
            assertTrue(source.packageNames.isNotEmpty())
            source.packageNames.forEach { packageName ->
                assertTrue(packageName.isNotBlank())
            }
        }
    }

    @Test
    fun `every configured package resolves back to its source`() {
        NotificationSourceRegistry.all.forEach { source ->
            source.packageNames.forEach { packageName ->
                assertEquals(source, NotificationSourceRegistry.find(packageName))
                assertTrue(
                    NotificationSourceRegistry.supportedPackages()
                        .contains(packageName.trim().lowercase(java.util.Locale.ROOT))
                )
            }
        }
    }

    @Test
    fun `no package is configured for two sources`() {
        val packages = NotificationSourceRegistry.all
            .flatMap { source -> source.packageNames }
            .map { it.trim().lowercase(java.util.Locale.ROOT) }

        assertEquals(packages.size, packages.toSet().size)
    }

    @Test
    fun `unknown package returns null`() {
        assertNull(NotificationSourceRegistry.find("com.unknown.app"))
    }
}
