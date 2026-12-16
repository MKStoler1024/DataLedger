package com.dataledger.app.sms

import com.dataledger.app.data.Carrier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class SmsPartsTest {

    private val full = "尊敬的客户:您当前查询的号码 15303651701，您的各项套餐使用情况如下：" +
        "5G畅享59元套餐:国内通话总量200分钟已使用0分钟;" +
        "手机上网国内流量(09)总量6224.05MB已使用0.00(上月结转)MB;" +
        "手机上网国内流量(09)总量10240.00MB已使用0.00MB;" +
        "100G校园通用流量包:手机上网国内流量(08)总量102400.00MB已使用102400.00MB;" +
        "40G校园通用流量包:手机上网国内流量(08)总量40960.00MB已使用23900.98MB;" +
        "校园100分钟超值包:国内通话总量100分钟已使用1分钟;" +
        "如查询更多信息，请登陆www.189.cn或下载电信营业厅。"

    @Test
    fun concatenatesAllPartsOfMultipartSmsBeforeParsing() {
        // 模拟长短信被拆成 3 个 PDU 分片
        val parts = listOf(
            "10001" to full.substring(0, full.length / 3),
            "10001" to full.substring(full.length / 3, full.length * 2 / 3),
            "10001" to full.substring(full.length * 2 / 3),
        )
        val bodies = SmsParts.concat(parts)
        assertEquals(1, bodies.size)
        assertEquals(full, bodies["10001"])

        val parsed = SmsParser.parse("10001", bodies.getValue("10001"))
        assertNotNull(parsed)
        assertEquals(Carrier.TELECOM, parsed!!.carrier)
        assertEquals(6, parsed.items.size)
        assertEquals(4, parsed.items.count { !it.isVoice })
    }

    @Test
    fun groupsBySenderAndPreservesOrder() {
        val bodies = SmsParts.concat(
            listOf(
                "10001" to "A1",
                "10086" to "B1",
                "10001" to "A2",
                "10086" to "B2",
            )
        )
        assertEquals("A1A2", bodies["10001"])
        assertEquals("B1B2", bodies["10086"])
        assertEquals(listOf("10001", "10086"), bodies.keys.toList())
    }
}
