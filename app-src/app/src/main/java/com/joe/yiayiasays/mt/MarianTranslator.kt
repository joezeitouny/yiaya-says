package com.joe.yiayiasays.mt

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer

/** Which language pair the on-device MT translates. */
enum class MtDirection(
    /** Asset prefix: "<prefix>-int8-encoder.onnx" / "<prefix>-int8-decoder.onnx". */
    val assetPrefix: String,
    /** Asset filename of the source-language sentencepiece export JSON. */
    val spmAsset: String,
    /** filesDir subdirectory holding this pair's copied assets. */
    val filesDirName: String,
    /** UI label for the direction toggle. */
    val label: String,
    /** Language of the OUTPUT (result-card label). */
    val targetLabel: String,
) {
    EN_TO_EL("opus-mt-en-el", "spm-source-export.json", "mt", "English → Greek", "Greek"),
    EL_TO_EN("opus-mt-el-en", "spm-el-source-export.json", "mt-el-en", "Greek → English", "English"),
}

/**
 * On-device MT: Opus-MT int8 Marian encoder+decoder via ONNX Runtime, greedy
 * decoding. Faithful port of the desktop spikes (ml/spike/test_translate_onnx*.py),
 * which produced 8/8 fluent sentences in each direction.
 *
 * Tensor contract (verified against the ONNX graphs, both directions):
 *   encoder: input_ids int64[1,N], attention_mask int64[1,N] -> last_hidden_state f32[1,N,D]
 *   decoder: input_ids int64[1,T], encoder_hidden_states f32[1,N,D],
 *            encoder_attention_mask int64[1,N] -> logits f32[1,T,V]
 * The decoder re-runs the whole target sequence each step (no KV-cache input),
 * seeded with <pad>=decoder_start, stopping at </s> or maxNew tokens.
 *
 * Both directions share this instance and BOTH pairs may stay resident: the
 * intro screen (v0.9.0) waits for both to warm up at launch, so switching
 * direction on the Translate screen is instant with no reload stall. (The
 * el→en tc-big pair alone is ~360MB int8; both together fit modern phones.)
 *
 * Models are copied out of assets on first use and loaded from disk so ORT can
 * memory-map them (avoids holding hundreds of MB byte[] in heap).
 */
class MarianTranslator(private val context: Context) {

    private class Slot {
        @Volatile var loaded = false
        lateinit var env: OrtEnvironment
        lateinit var vocab: MarianVocab
        lateinit var tokenizer: UnigramTokenizer
        lateinit var encoder: OrtSession
        lateinit var decoder: OrtSession
    }

    private val slots = HashMap<MtDirection, Slot>()

    /** Idempotent; copies assets + builds sessions for [direction]. Call from a background thread. */
    @Synchronized
    fun load(direction: MtDirection = MtDirection.EN_TO_EL) {
        val slot = slots.getOrPut(direction) { Slot() }
        if (slot.loaded) return
        // v0.9.0: no eviction — both pairs may stay resident so the intro
        // screen can pre-warm both directions and switching is instant.
        slot.env = OrtEnvironment.getEnvironment()
        val dir = File(context.filesDir, direction.filesDirName).apply { mkdirs() }
        val encFile = copyAsset("${direction.assetPrefix}-int8-encoder.onnx", File(dir, "encoder.onnx"))
        val decFile = copyAsset("${direction.assetPrefix}-int8-decoder.onnx", File(dir, "decoder.onnx"))
        val vocabFile = copyAsset("${direction.assetPrefix}-vocab.json", File(dir, "vocab.json"))
        val spmFile = copyAsset(direction.spmAsset, File(dir, "spm-source.json"))

        slot.vocab = MarianVocab(vocabFile.readText())
        slot.tokenizer = UnigramTokenizer(spmFile.readText())

        val opts = OrtSession.SessionOptions()
        slot.encoder = slot.env.createSession(encFile.absolutePath, opts)
        slot.decoder = slot.env.createSession(decFile.absolutePath, opts)
        slot.loaded = true
    }

    fun isReady(direction: MtDirection = MtDirection.EN_TO_EL): Boolean = slots[direction]?.loaded == true

    /** Back-compat: EN→EL readiness (existing call sites gate on this). */
    val isReady: Boolean get() = isReady(MtDirection.EN_TO_EL)

    /**
     * Translate one English sentence to Greek. Blocking; run off the main thread.
     * Returns the Greek text ("" if the input is blank or the model yields nothing).
     */
    fun translate(sent: String, maxNew: Int = 64): String =
        translate(sent, MtDirection.EN_TO_EL, maxNew)

    /** Translate one sentence in [direction]. Blocking; run off the main thread. */
    @Synchronized
    fun translate(sent: String, direction: MtDirection, maxNew: Int = 64): String {
        load(direction)
        val trimmed = sent.trim()
        if (trimmed.isEmpty()) return ""
        return decode(slots.getValue(direction), trimmed, maxNew)
    }

    /**
     * Paragraph-aware translation in [direction]: split on newlines, then on
     * sentence enders (. ! ? … ; — Greek questions often end in ;). Each
     * sentence becomes its own chunk (a sentence over [maxChunkTokens] source
     * tokens is word-packed instead), translated, and rejoined — chunks within
     * a line with spaces, lines with newlines, so menu/paragraph structure
     * survives. Sentences are deliberately NOT merged into bigger chunks: the
     * smaller en-el model translates the first sentence of multi-sentence input
     * and emits EOS, dropping the rest (observed on-device, v0.7.0), and both
     * models were trained on single-sentence NMT pairs.
     */
    @Synchronized
    fun translateParagraph(text: String, direction: MtDirection, maxChunkTokens: Int = 400): String {
        load(direction)
        val slot = slots.getValue(direction)
        val outLines = ArrayList<String>()
        for (rawLine in text.split('\n')) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val translated = packChunks(slot, line, maxChunkTokens).joinToString(" ") { chunk ->
                // ~1.5 target tokens per source token, clamped for decoder safety.
                val maxNew = (countTokens(slot, chunk) * 3 / 2).coerceIn(64, 384)
                decode(slot, chunk, maxNew)
            }
            outLines.add(translated)
        }
        return outLines.joinToString("\n")
    }

    private fun countTokens(slot: Slot, text: String): Int =
        slot.tokenizer.encode(text, slot.vocab).size

    /** One chunk per sentence; a sentence over the cap is word-packed instead. */
    private fun packChunks(slot: Slot, line: String, maxTokens: Int): List<String> {
        val sentences = line.split(Regex("(?<=[.!?…;])\\s+")).filter { it.isNotBlank() }
        val out = ArrayList<String>()
        for (sentence in sentences) {
            if (countTokens(slot, sentence) > maxTokens) {
                out.addAll(packWords(slot, sentence, maxTokens))
            } else {
                out.add(sentence)
            }
        }
        return out
    }

    /** Word-level packing for a single sentence that exceeds the token cap. */
    private fun packWords(slot: Slot, sentence: String, maxTokens: Int): List<String> {
        val out = ArrayList<String>()
        val cur = StringBuilder()
        for (word in sentence.split(' ').filter { it.isNotBlank() }) {
            if (cur.isEmpty()) {
                cur.append(word)
            } else {
                val candidate = "$cur $word"
                if (countTokens(slot, candidate) > maxTokens) {
                    out.add(cur.toString())
                    cur.setLength(0)
                    cur.append(word)
                } else {
                    cur.setLength(0)
                    cur.append(candidate)
                }
            }
        }
        if (cur.isNotEmpty()) out.add(cur.toString())
        return out
    }

    /** Greedy encode→decode for one chunk. Returns "" for blank input. */
    private fun decode(slot: Slot, sent: String, maxNew: Int): String {
        val trimmed = sent.trim()
        if (trimmed.isEmpty()) return ""

        val ids = slot.tokenizer.encode(trimmed, slot.vocab)
        val n = ids.size
        val mask = LongArray(n) { 1L }

        // ----- encoder -----
        val idsTensor = OnnxTensor.createTensor(slot.env, LongBuffer.wrap(ids), longArrayOf(1L, n.toLong()))
        val maskTensor = OnnxTensor.createTensor(slot.env, LongBuffer.wrap(mask), longArrayOf(1L, n.toLong()))
        val hiddenArr: FloatArray
        val hiddenDim: Int
        slot.encoder.run(mapOf("input_ids" to idsTensor, "attention_mask" to maskTensor)).use { encResult ->
            val hiddenTensor = encResult.get("last_hidden_state").get() as OnnxTensor
            val buf = hiddenTensor.floatBuffer
            val total = buf.remaining()
            hiddenArr = FloatArray(total)
            buf.get(hiddenArr)
            hiddenDim = total / n
        }
        idsTensor.close()
        maskTensor.close()

        // Decoder inputs that stay constant across steps.
        val encMaskTensor = OnnxTensor.createTensor(slot.env, LongBuffer.wrap(mask), longArrayOf(1L, n.toLong()))
        val encHiddenTensor = OnnxTensor.createTensor(
            slot.env, FloatBuffer.wrap(hiddenArr), longArrayOf(1L, n.toLong(), hiddenDim.toLong()),
        )

        // ----- greedy decode -----
        val outIds = ArrayList<Int>(maxNew)
        var decIds = longArrayOf(slot.vocab.decoderStartId.toLong())
        var curLen = 1
        val vocabSize = slot.vocab.vocabSize

        try {
            for (_ in 0 until maxNew) {
                val decTensor = OnnxTensor.createTensor(slot.env, LongBuffer.wrap(decIds), longArrayOf(1L, curLen.toLong()))
                var nxt = slot.vocab.eosId
                slot.decoder.run(
                    mapOf(
                        "input_ids" to decTensor,
                        "encoder_hidden_states" to encHiddenTensor,
                        "encoder_attention_mask" to encMaskTensor,
                    ),
                ).use { decResult ->
                    val logitsTensor = decResult.get("logits").get() as OnnxTensor
                    val lb = logitsTensor.floatBuffer
                    val offset = (curLen - 1) * vocabSize
                    var bestVal = lb.get(offset)
                    var bestIdx = 0
                    for (v in 1 until vocabSize) {
                        val x = lb.get(offset + v)
                        if (x > bestVal) { bestVal = x; bestIdx = v }
                    }
                    nxt = bestIdx
                }
                decTensor.close()

                if (nxt == slot.vocab.eosId) break
                outIds.add(nxt)
                val grown = LongArray(curLen + 1)
                System.arraycopy(decIds, 0, grown, 0, curLen)
                grown[curLen] = nxt.toLong()
                decIds = grown
                curLen++
            }
        } finally {
            encMaskTensor.close()
            encHiddenTensor.close()
        }

        return slot.vocab.decode(outIds)
    }

    /** Copy an asset to [target] unless already present; atomic via temp+rename. */
    private fun copyAsset(assetName: String, target: File): File {
        if (target.exists()) return target
        val tmp = File(target.parentFile, target.name + ".tmp")
        context.assets.open(assetName).use { input ->
            tmp.outputStream().use { output -> input.copyTo(output) }
        }
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
        return target
    }
}