package ai.fd.thinklet.app.catrecorder.analysis

/** 推論の方式 */
enum class InferenceBackend {
    /** CPU だけで動かす。初期化がすぐ終わる */
    CPU,

    /** GPU で動かし、GPU が対応していない後処理だけ CPU で動かす。初期化に十数秒かかる */
    GPU_WITH_CPU,
}

/** 起動直後の CPU から切り替える推論の方式。切り替えないときは null */
internal fun upgradeBackend(gpuAvailable: Boolean): InferenceBackend? = if (gpuAvailable) InferenceBackend.GPU_WITH_CPU else null

/** 入力を 1 つ取り、出力を 1 つ返すモデルの推論 */
internal interface InferenceEngine : AutoCloseable {
    val name: String

    fun run(input: FloatArray): FloatArray
}

/**
 * [initial] で推論しながら、別スレッドで準備のできた推論を [offer] で受け取り、次の推論から切り替える。
 * [run] は同じスレッドから呼び出すこと。
 */
internal class SwitchableEngine(
    initial: InferenceEngine,
) : InferenceEngine {
    private val lock = Any()
    private var current: InferenceEngine = initial
    private var pending: InferenceEngine? = null
    private var closed = false

    override val name: String
        get() = synchronized(lock) { current.name }

    /** [engine] に切り替える。すでに閉じていれば [engine] を閉じる */
    fun offer(engine: InferenceEngine) {
        val rejected =
            synchronized(lock) {
                if (closed) {
                    engine
                } else {
                    pending.also { pending = engine }
                }
            }
        rejected?.close()
    }

    override fun run(input: FloatArray): FloatArray {
        val replaced =
            synchronized(lock) {
                val next = pending ?: return@synchronized null
                pending = null
                current.also { current = next }
            }
        replaced?.close()
        return current.run(input)
    }

    override fun close() {
        val engines =
            synchronized(lock) {
                if (closed) return
                closed = true
                listOfNotNull(current, pending).also { pending = null }
            }
        engines.forEach { it.close() }
    }
}
