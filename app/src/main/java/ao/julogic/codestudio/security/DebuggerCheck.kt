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
