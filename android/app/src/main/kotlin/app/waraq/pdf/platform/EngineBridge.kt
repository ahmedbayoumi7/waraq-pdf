package app.waraq.pdf.platform

/** Snapshot of the native Rust core engine availability and metadata. */
data class EngineStatus(
    val loaded: Boolean,
    val name: String,
    val version: String,
    val summary: String,
)

/**
 * Safe reflection bridge to UniFFI-generated `uniffi.waraq_core` bindings.
 *
 * Using reflection inside `runCatching` ensures the Android app and pure JVM unit tests
 * compile and start cleanly even before `uniffi-bindgen` generates Kotlin bindings in CI
 * or when `libwaraq_core.so` is absent.
 */
object EngineBridge {
    private const val NATIVE_LIB_NAME = "waraq_core"
    private const val UNIFFI_CLASS_NAME = "uniffi.waraq_core.Waraq_coreKt"

    fun status(): EngineStatus {
        return runCatching {
            System.loadLibrary(NATIVE_LIB_NAME)

            val bridgeClass = Class.forName(UNIFFI_CLASS_NAME)
            val healthCheck = bridgeClass.getMethod("engineHealthCheck").invoke(null) as? String
                ?: "unknown"
            val engineInfo = bridgeClass.getMethod("getEngineInfo").invoke(null)
                ?: error("getEngineInfo() returned null")

            val infoClass = engineInfo.javaClass
            val name = infoClass.getMethod("getName").invoke(engineInfo) as? String
                ?: "Waraq PDF Core"
            val version = infoClass.getMethod("getVersion").invoke(engineInfo) as? String
                ?: "unknown"

            EngineStatus(
                loaded = true,
                name = name,
                version = version,
                summary = healthCheck,
            )
        }.getOrElse { error ->
            val reason = error.message?.takeIf { it.isNotBlank() } ?: error::class.java.simpleName
            EngineStatus(
                loaded = false,
                name = "Waraq PDF Core",
                version = "unavailable",
                summary = "Native engine not loaded: $reason",
            )
        }
    }
}
