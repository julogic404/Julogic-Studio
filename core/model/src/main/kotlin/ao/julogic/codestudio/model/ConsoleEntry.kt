package ao.julogic.codestudio.model

data class ConsoleEntry(
    val type: String,  // log, warn, error, info
    val message: String,
    val timestamp: Long,
    var count: Int = 1
)
