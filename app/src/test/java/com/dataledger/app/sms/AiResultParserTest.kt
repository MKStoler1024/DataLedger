package com.dataledger.app.sms

import com.dataledger.app.data.Carrier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiResultParserTest {

    private val sampleJson = """
        ```json
        {
          "phone_number": "15303651701",
          "balance_yuan": 46.8,
          "items": [
            {"package_name": "5G畅享59元套餐", "resource": "手机上网国内流量(09)", "unit": "MB",
             "total": 6224.05, "used": 0.0, "is_carryover": true, "is_voice": false},
            {"package_name": "5G畅享59元套餐", "resource": "国内通话", "unit": "分钟",
             "total": 200, "used": 0, "is_carryover": false, "is_voice": true}
          ],
          "purchase": {"detected": false, "mb": 0},
          "hint": "本月还有 6GB 结转流量，月底清零前记得用完"
        }
        ```
    """.trimIndent()

    @Test
    fun parsesAiJsonWithCodeFence() {
        val r = AiResultParser.parse(sampleJson, Carrier.TELECOM, "raw")
        assertNotNull(r)
        r!!
        assertEquals("15303651701", r.phoneNumber)
        assertEquals(46.8, r.balanceYuan!!, 0.001)
        assertEquals(2, r.items.size)
        val data = r.items.first { !it.isVoice }
        assertTrue(data.isCarryover)
        assertEquals(6224.05, data.total, 0.001)
        assertEquals("本月还有 6GB 结转流量，月底清零前记得用完", r.aiHint)
        assertFalse(r.isPurchaseAck)
    }

    @Test
    fun detectsPurchaseFromAiOutput() {
        val json = """{"phone_number":null,"balance_yuan":null,"items":[],
            "purchase":{"detected":true,"mb":2048},"hint":""}"""
        val r = AiResultParser.parse(json, Carrier.TELECOM, "raw")
        assertNotNull(r)
        assertTrue(r!!.isPurchaseAck)
        assertEquals(2048.0, r.purchaseMB!!, 0.001)
        assertNull(r.aiHint)
    }

    @Test
    fun dropsInvalidItemsAndReturnsNullWhenNothingUsable() {
        val json = """{"phone_number":"bad","balance_yuan":null,
            "items":[{"package_name":"x","resource":"y","unit":"MB","total":"NaN","used":0}],
            "purchase":{"detected":false,"mb":0},"hint":""}"""
        assertNull(AiResultParser.parse(json, Carrier.TELECOM, "raw"))
    }

    @Test
    fun returnsNullForNonJson() {
        assertNull(AiResultParser.parse("抱歉，我无法解析这段内容", Carrier.TELECOM, "raw"))
        assertNull(AiResultParser.parse("{broken", Carrier.TELECOM, "raw"))
    }
}
