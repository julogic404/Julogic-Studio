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

package ao.julogic.codestudio.security

import android.os.Debug
import ao.julogic.codestudio.BuildConfig

/**
 * Detecção de debugger (opcional).
 *
 * Em builds release, se um debugger JDWP estiver anexado ao processo
 * consideramos suspeito. Em debug builds ignoramos (a IDE anexa).
 */
object DebuggerCheck {

    /** true se um debugger está actualmente anexado (apenas relevante em release). */
    fun isDebuggerAttached(): Boolean {
        if (BuildConfig.DEBUG) return false
        return Debug.isDebuggerConnected() || Debug.waitingForDebugger()
    }
}
