package com.amitdevstudio.dlora

import com.amitdevstudio.dlora.torrent.IpFilterList
import org.junit.Assert.assertEquals
import org.junit.Test

class IpFilterTest {
    @Test fun formats() {
        val text = """
            # comment
            Bad people:1.2.3.4-1.2.3.255
            001.009.096.105 - 001.009.096.110 , 000 , Some range
            005.005.005.005 - 005.005.005.006 , 200 , allowed (level above 127)
            10.0.0.0/8
            9.9.9.9
            not an ip
        """.trimIndent()
        assertEquals(
            listOf("1.2.3.4" to "1.2.3.255", "1.9.96.105" to "1.9.96.110", "10.0.0.0" to "10.255.255.255", "9.9.9.9" to "9.9.9.9"),
            IpFilterList.parse(text),
        )
    }
}
