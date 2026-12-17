package io.github.librebuds.popup
import org.junit.Assert.assertEquals
import org.junit.Test
class Huawei6iColorTest {
    @Test fun manifestColors() {
        assertEquals("01", huawei6iColor(1))
        assertEquals("02", huawei6iColor(2))
        assertEquals("07", huawei6iColor(7))
        assertEquals("02", huawei6iColor(null))
        assertEquals("02", huawei6iColor(255))
    }
}
