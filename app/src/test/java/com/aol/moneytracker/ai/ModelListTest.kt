package com.aol.moneytracker.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelListTest {

    private fun config(model: String, key: String = "k", url: String = "https://api.example.com/v1") =
        AiSettings.Config(url, key, model)

    @Test
    fun `models split by line comma or semicolon`() {
        val list = config("fast-a\nfast-b, slow-c;fast-a").candidates()
        assertEquals(listOf("fast-a", "fast-b", "slow-c"), list.map { it.model })
        assertTrue(list.all { it.baseUrl == "https://api.example.com/v1" && it.apiKey == "k" })
    }

    @Test
    fun `a model can live on another provider`() {
        val list = config("a\nb | https://other.example/v1 | other-key").candidates()
        assertEquals("https://api.example.com/v1", list[0].baseUrl)
        assertEquals("https://other.example/v1", list[1].baseUrl)
        assertEquals("other-key", list[1].apiKey)
        assertEquals("b", list[1].model)
    }

    @Test
    fun `a model needs a key unless the server is local`() {
        assertFalse(config("a", key = "").isReady)
        assertTrue(config("a", key = "", url = "http://10.0.2.2:8080/v1").isReady)
    }

    @Test
    fun `a blank model list is not ready`() {
        assertFalse(config(" \n , ").isReady)
    }
}
