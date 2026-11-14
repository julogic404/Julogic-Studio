package ao.julogic.codestudio.lang.emmet

import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class EmmetTest {
    @Test
    fun expandsBasicTag() {
        val out = Emmet.expand("div")
        assertNotNull(out)
        assertTrue(out!!.contains("<div"))
    }

    @Test
    fun expandsBootstrapSnippet() {
        val out = Emmet.expand("bs-modal")
        assertNotNull(out)
        assertTrue(out!!.contains("modal"))
    }
}
