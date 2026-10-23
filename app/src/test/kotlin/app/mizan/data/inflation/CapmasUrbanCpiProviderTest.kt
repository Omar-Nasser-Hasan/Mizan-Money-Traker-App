// Copyright (c) 2026 Mizan contributors
package app.mizan.data.inflation

import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.math.BigDecimal
import java.time.YearMonth

class CapmasUrbanCpiProviderTest {
    @Test
    fun `fetch selects Urban Egypt and parses decimal monthly rates`() {
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody(VALID_RESPONSE))
        server.start()
        try {
            val testUrl = server.url("/api/Indicator/IndicatorFilter?IndicatorId=2268&SubSubjectId=13").toString()
            val provider = CapmasUrbanCpiProvider(OkHttpClient(), testUrl)
            val result = kotlinx.coroutines.runBlocking { provider.fetch() }
            val request = server.takeRequest()

            assertEquals("/api/Indicator/IndicatorFilter", request.requestUrl?.encodedPath)
            assertEquals("2268", request.requestUrl?.queryParameter("IndicatorId"))
            assertEquals("13", request.requestUrl?.queryParameter("SubSubjectId"))
            assertEquals(2, result.size)
            assertEquals(YearMonth.parse("2026-08"), result[0].month)
            assertEquals(BigDecimal("0.1"), result[0].changePct)
            assertEquals(YearMonth.parse("2026-09"), result[1].month)
            assertEquals(BigDecimal("1.3"), result[1].changePct)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `parser rejects missing months`() {
        val body = VALID_RESPONSE.replace("\"year\":2026,\"month\":9", "\"year\":2026,\"month\":10")

        assertThrows(IllegalArgumentException::class.java) { CapmasUrbanCpiProvider(OkHttpClient()).parse(body) }
    }

    @Test
    fun `parser rejects response with no urban series`() {
        val body = VALID_RESPONSE.replace("Urban Egypt", "Urban Cities")

        assertThrows(IllegalStateException::class.java) { CapmasUrbanCpiProvider(OkHttpClient()).parse(body) }
    }

    @Test
    fun `parser corrects the annual figure returned for June 2020 monthly inflation`() {
        val body =
            """{"state":true,"data":[{"filterTranslations":[{"locale":"en","name":"Urban Egypt"}],"data":[{"year":2020,"month":5,"value":0.0},{"year":2020,"month":6,"value":5.6},{"year":2020,"month":7,"value":0.4}]}]}"""

        val result = CapmasUrbanCpiProvider(OkHttpClient()).parse(body)

        assertEquals(BigDecimal("0.1"), result[1].changePct)
    }

    private companion object {
        const val VALID_RESPONSE =
            """{"state":true,"data":[{"filterTranslations":[{"locale":"en","name":"Total Egypt"}],"data":[{"year":2026,"month":8,"value":0.2},{"year":2026,"month":9,"value":1.5}]},{"filterTranslations":[{"locale":"en","name":"Urban Egypt"}],"data":[{"year":2026,"month":8,"value":0.1},{"year":2026,"month":9,"value":1.3}]},{"filterTranslations":[{"locale":"en","name":"Rural Egypt"}],"data":[{"year":2026,"month":8,"value":0.4},{"year":2026,"month":9,"value":1.8}]}]}"""
    }
}
