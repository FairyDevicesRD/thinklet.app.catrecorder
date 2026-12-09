package ai.fd.thinklet.app.catrecorder.analysis

import android.content.Context
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.Environment
import java.io.File

/** GPU のコンパイル結果のうち、[cacheKey] 以外（アプリを更新する前のもの）のファイル名 */
internal fun staleGpuCacheFiles(
    names: List<String>,
    cacheKey: String,
): List<String> = names.filterNot { it.startsWith("${cacheKey}_") }

/**
 * GPU の設定。コンパイル結果を [serializationDir] に [cacheKey] で残し、2 回目以降の起動で使う。
 * 優先度は既定のままにする。録画はカメラからエンコーダに直接書き込み、OpenGL で GPU を取り合わないため。
 * 優先度を下げると、推論が約 0.5 秒から約 1.3 秒に遅くなる。
 */
internal fun gpuOptions(
    serializationDir: String,
    cacheKey: String,
): CompiledModel.GpuOptions =
    CompiledModel.GpuOptions(
        serializationDir = serializationDir,
        modelCacheKey = cacheKey,
        serializeProgramCache = true,
        serializeExternalTensors = true,
    )

/** LiteRT の [CompiledModel] による推論。入出力のバッファを使い回す */
internal class LiteRtEngine private constructor(
    override val name: String,
    private val model: CompiledModel,
) : InferenceEngine {
    private val inputBuffers = model.createInputBuffers()
    private val outputBuffers = model.createOutputBuffers()

    /** 入力の形（[1, 高さ, 幅, チャンネル]） */
    val inputShape: List<Int> = checkNotNull(model.getInputTensorType(INPUT_NAME).layout).dimensions

    override fun run(input: FloatArray): FloatArray {
        inputBuffers[0].writeFloat(input)
        model.run(inputBuffers, outputBuffers)
        return outputBuffers[0].readFloat()
    }

    override fun close() {
        inputBuffers.forEach { it.close() }
        outputBuffers.forEach { it.close() }
        model.close()
    }

    companion object {
        private const val INPUT_NAME = "images"

        fun create(
            context: Context,
            environment: Environment,
            modelPath: String,
            backend: InferenceBackend,
            cpuThreads: Int,
        ): LiteRtEngine {
            val options =
                when (backend) {
                    InferenceBackend.CPU ->
                        CompiledModel.Options(Accelerator.CPU).apply {
                            cpuOptions = CompiledModel.CpuOptions(numThreads = cpuThreads)
                        }
                    // GPU だけを指定すると、GPU が対応していない末尾の後処理（INT64 や GATHER_ND など）でコンパイルに失敗する
                    InferenceBackend.GPU_WITH_CPU ->
                        CompiledModel.Options(Accelerator.GPU, Accelerator.CPU).apply {
                            gpuOptions = gpuOptions(context, modelPath)
                        }
                }
            val model = CompiledModel.create(context.assets, modelPath, options, environment)
            return LiteRtEngine(backend.name, model)
        }

        /** GPU のコンパイル結果をファイルに残し、2 回目以降の起動で使う */
        private fun gpuOptions(
            context: Context,
            modelPath: String,
        ): CompiledModel.GpuOptions {
            val cacheDir = File(context.cacheDir, "litert_gpu").apply { mkdirs() }
            // アプリを更新するとモデルが変わりうるので、更新日時でキャッシュを分ける
            val lastUpdateTime = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
            val cacheKey = "${File(modelPath).nameWithoutExtension}-$lastUpdateTime"
            staleGpuCacheFiles(cacheDir.list().orEmpty().toList(), cacheKey).forEach { File(cacheDir, it).delete() }
            return gpuOptions(cacheDir.absolutePath, cacheKey)
        }
    }
}
