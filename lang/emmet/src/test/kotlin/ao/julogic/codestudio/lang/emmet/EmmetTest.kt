/*
 * Copyright 2026 JuLogic 404
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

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
