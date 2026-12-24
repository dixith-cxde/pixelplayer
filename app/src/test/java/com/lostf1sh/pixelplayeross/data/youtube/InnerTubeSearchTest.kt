package com.lostf1sh.pixelplayeross.data.youtube

import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assertions.fail
import org.junit.jupiter.api.Test

class InnerTubeSearchTest {
    private val song = """{"musicResponsiveListItemRenderer":{"flexColumns":[
        {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[
            {"text":"Nights","navigationEndpoint":{"watchEndpoint":{"videoId":"abcdefghijk"}}}]}}},
        {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Frank Ocean"}]}}}]}}"""

    /** A client that never reaches the network; [fails] decides by request body. */
    private fun client(fails: (String) -> Boolean) = InnerTubeClient(
        OkHttpClient.Builder().addInterceptor { chain ->
            val body = Buffer().also { chain.request().body!!.writeTo(it) }.readUtf8()
            if (fails(body)) throw IOException("dropped")
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body((if (SONGS in body) song else "{}").toResponseBody()).build()
        }.build()
    )

    @Test
    fun `a failed part leaves the other results`() = runTest {
        val result = client { ALBUMS in it }.search("nights")

        assertEquals(listOf("Nights"), result.songs.map { it.title })
        assertTrue(result.albums.isEmpty())
    }

    @Test
    fun `a dropped request is tried again`() = runTest {
        val songRequests = AtomicInteger()

        val result = client { SONGS in it && songRequests.incrementAndGet() == 1 }.search("nights")

        assertEquals(1, result.songs.size)
        assertEquals(2, songRequests.get())
    }

    @Test
    fun `nothing loaded is a failure, not an empty result`() = runTest {
        try {
            client { true }.search("nights")
        } catch (_: IOException) {
            return@runTest
        }
        fail<Unit>("expected the search to fail")
    }

    private companion object {
        const val SONGS = "EgWKAQIIAWoMEAMQBBAJEA4QChAF"
        const val ALBUMS = "EgWKAQIYAWoMEAMQBBAJEA4QChAF"
    }
}
