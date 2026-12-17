package io.github.librebuds.media
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
class HuaweiMediaTest {
    @Test fun knownColors() {
        assertEquals("01",HuaweiMedia.colorCode("freebuds-6i",1))
        assertEquals("02",HuaweiMedia.colorCode("freebuds-6i",2))
        assertEquals("07",HuaweiMedia.colorCode("freebuds-6i",7))
        assertEquals("02",HuaweiMedia.colorCode("freebuds-6i",null))
        assertEquals("default",HuaweiMedia.colorCode("freebuds-pro-5",null))
    }
    @Test fun exactModels() {
        assertEquals("000153",HuaweiMedia.models["freebuds-6i"])
        assertFalse(HuaweiMedia.models.containsKey("generic"))
    }
}
