package com.dataledger.app.sms

import com.dataledger.app.data.Carrier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsParserTest {

    /** 2026-12-16 真机截图里的电信 10001「108」回复原文 */
    private val telecom108 = "尊敬的客户:您当前查询的号码 15303651701，您的各项套餐使用情况如下：" +
        "5G畅享59元套餐:国内通话总量200分钟已使用0分钟;" +
        "手机上网国内流量(09)总量6224.05MB已使用0.00(上月结转)MB;" +
        "手机上网国内流量(09)总量10240.00MB已使用0.00MB;" +
        "100G校园通用流量包:手机上网国内流量(08)总量102400.00MB已使用102400.00MB;" +
        "40G校园通用流量包:手机上网国内流量(08)总量40960.00MB已使用23900.98MB;" +
        "校园100分钟超值包:国内通话总量100分钟已使用1分钟;" +
        "如查询更多信息，请登陆www.189.cn或下载电信营业厅。"

    @Test
    fun parsesTelecom108IntoStructuredItems() {
        val r = SmsParser.parse("10001", telecom108)
        assertNotNull(r)
        r!!
        assertEquals(Carrier.TELECOM, r.carrier)
        assertEquals("15303651701", r.phoneNumber)
        assertEquals(6, r.items.size)

        val data = r.items.filter { !it.isVoice }
        assertEquals(4, data.size)
        assertEquals(6224.05 + 10240.0 + 102400.0 + 40960.0, data.sumOf { it.total }, 0.01)
        assertEquals(102400.0 + 23900.98, data.sumOf { it.used }, 0.01)
        assertEquals(6224.05 + 10240.0 + 17059.02, data.sumOf { it.remaining }, 0.01)
    }

    @Test
    fun recognizesCarryoverMarkerAndPackageInheritance() {
        val r = SmsParser.parse("10001", telecom108)!!
        val data = r.items.filter { !it.isVoice }
        val carry = data.filter { it.isCarryover }
        assertEquals(1, carry.size)
        assertEquals("5G畅享59元套餐", carry[0].packageName)
        assertEquals("手机上网国内流量(09)", carry[0].resource)
        assertEquals(6224.05, carry[0].remaining, 0.01)

        // 不带冒号的条目继承上一个套餐名
        val base = data.first { !it.isCarryover && it.packageName == "5G畅享59元套餐" && it.total == 10240.0 }
        assertEquals("手机上网国内流量(09)", base.resource)

        val campus100 = data.first { it.packageName == "100G校园通用流量包" }
        assertEquals(102400.0, campus100.total, 0.01)
        assertEquals(0.0, campus100.remaining, 0.01)
        assertFalse(campus100.isCarryover)

        val campus40 = data.first { it.packageName == "40G校园通用流量包" }
        assertEquals(17059.02, campus40.remaining, 0.01)
    }

    @Test
    fun parsesVoiceMinutesSeparately() {
        val r = SmsParser.parse("10001", telecom108)!!
        val voice = r.items.filter { it.isVoice }
        assertEquals(2, voice.size)
        assertEquals(300.0, voice.sumOf { it.total }, 0.01)
        assertEquals(1.0, voice.sumOf { it.used }, 0.01)
        assertTrue(voice.all { it.unit == "分钟" })
    }

    @Test
    fun recognizesPurchaseAck() {
        val r = SmsParser.parse("10001", "【中国电信】您已成功订购10GB流量包，当月有效。")
        assertNotNull(r)
        assertTrue(r!!.isPurchaseAck)
        assertEquals(10240.0, r.purchaseMB!!, 0.01)
    }

    @Test
    fun ignoresNonCarrierSenders() {
        assertNull(SmsParser.parse("10690000", telecom108))
        assertNull(SmsParser.parse("12345", "任意内容"))
    }

    @Test
    fun mobileRemainingOnlyMultipleSegments() {
        val body = "【流量查询】尊敬的客户，您好！截至12月16日21时57分，您（188****9154）本月国内通用流量剩余0GB。" +
            "其它流量剩余情况：国内定向流量剩余125.21GB。回复“GXLL”查询共享流量详情。"
        val r = SmsParser.parse("10086", body)
        assertNotNull(r)
        val items = r!!.items
        assertEquals(2, items.size)
        assertEquals("国内通用流量", items[0].resource)
        assertEquals(0.0, items[0].remaining, 0.01)
        assertEquals("国内定向流量", items[1].resource)
        assertEquals(125.21 * 1024, items[1].total, 0.01)
    }

    @Test
    fun mobileSharedDataReply() {
        val body = "【流量查询】尊敬的客户，您好！截至12月16日21时09分，您（188****）本月已使用主号家庭共享流量：13.82GB，剩余：11.23GB。" +
            "详情可登录中国移动App 查看流量产品使用明细。【中国移动】"
        val r = SmsParser.parse("10086", body)
        assertNotNull(r)
        val item = r!!.items.single()
        assertEquals("共享流量", item.resource)
        assertEquals(13.82 * 1024, item.used, 0.01)
        assertEquals(11.23 * 1024, item.remaining, 0.01)
        assertEquals(25.05 * 1024, item.total, 0.01)
    }

    @Test
    fun genericFallbackForOtherCarriers() {
        val body = "尊敬的客户，您本月已使用流量2.5GB，剩余流量7.5GB。"
        val r = SmsParser.parse("10086", body)
        assertNotNull(r)
        assertEquals(Carrier.MOBILE, r!!.carrier)
        assertEquals(1, r.items.size)
        assertEquals(10 * 1024.0, r.items[0].total, 0.01)
        assertEquals(2.5 * 1024.0, r.items[0].used, 0.01)
    }
}
