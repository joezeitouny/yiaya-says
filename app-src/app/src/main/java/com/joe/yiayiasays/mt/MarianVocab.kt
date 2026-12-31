package com.joe.yiayiasays.mt

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.int

/**
 * Marian vocab.json (piece -> id) for any Marian MT direction (EN→EL or EL→EN),
 * plus id->piece and the special-token ids. Mirrors the desktop spikes'
 * MarianVocab. Special ids are read from vocab.json itself; the hardcoded
 * fallbacks are the EN→EL values (</s>=0, <unk>=1, <pad>=64825) and only fire
 * if a vocab.json lacks them — the EL→EN tc-big vocab has all three
 * (</s>=25697, <unk>=30496, <pad>=58828 == decoder_start_token_id).
 *
 * Pure Kotlin (no Android deps) so it is unit-testable on the JVM.
 */
class MarianVocab(vocabJson: String) {

    val pieceToId: Map<String, Int>
    private val idToPiece: HashMap<Int, String>

    val eosId: Int
    val unkId: Int
    val padId: Int

    /** Number of vocab entries; also the decoder logits' last dimension. */
    val vocabSize: Int

    init {
        val root = Json.parseToJsonElement(vocabJson).jsonObject
        val map = HashMap<String, Int>(root.size * 2)
        for ((piece, el) in root) {
            map[piece] = el.jsonPrimitive.int
        }
        pieceToId = map
        idToPiece = HashMap(map.size * 2)
        for ((piece, id) in map) idToPiece[id] = piece

        eosId = map["</s>"] ?: 0
        unkId = map["<unk>"] ?: 1
        padId = map["<pad>"] ?: 64825
        vocabSize = map.size
    }

    /** generation_config.json decoder_start_token_id (== <pad>). */
    val decoderStartId: Int get() = padId

    fun pieceForId(id: Int): String? = idToPiece[id]

    /**
     * Mirror of the desktop detokenizer: stop at eos, a leading U+2581 becomes a
     * space, otherwise concatenate pieces, then trim.
     */
    fun decode(ids: List<Int>): String {
        val sb = StringBuilder()
        for (id in ids) {
            if (id == eosId) break
            val p = idToPiece[id] ?: continue
            if (p.startsWith("\u2581")) sb.append(' ').append(p, 1, p.length)
            else sb.append(p)
        }
        return sb.toString().trim()
    }
}