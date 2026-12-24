package com.amitdevstudio.dlora

import com.amitdevstudio.dlora.download.Ftp
import org.junit.Assert.assertEquals
import org.junit.Test

class FtpTest {
    @Test fun links() {
        assertEquals(Ftp.Login(false, "ftp.example.com", 21, "/pub/a b.iso", "anonymous", "anonymous@"), Ftp.login("ftp://ftp.example.com/pub/a%20b.iso"))
        assertEquals(Ftp.Login(false, "h", 2121, "/x.zip", "me", "p@ss:1"), Ftp.login("ftp://me:p%40ss%3A1@h:2121/x.zip"))
        assertEquals(Ftp.Login(true, "h", 990, "/x", "u", "s"), Ftp.login("ftps://h/x", "u", "s"))
        assertEquals("a b.iso", Ftp.nameOf("ftp://h/pub/a%20b.iso"))
    }
}
