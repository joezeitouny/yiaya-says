package com.joe.yiayiasays.mt

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.text.Normalizer

/**
 * Pure-Kotlin port of sentencepiece's unigram `EncodeOptimized`, validated 48/48
 * against the reference library (spec: ml/spike/ref_tokenizer.py).
 *
 * Loads the exported SOURCE (EN) unigram model (models/spm-source-export.json):
 *   { "model": "unigram", "normalizer": "nmt_nfkc",
 *     "pieces": [[piece, score], ...] }
 * Reserved pieces <unk>/<s>/</s> are CONTROL tokens, never segmentation
 * candidates. unk edge score = min(normal piece scores) - 10.0 (kUnkPenalty).
 * This model has NO byte-fallback, so unknown characters become <unk>.
 *
 * Pipeline: normalize (NFKC -> split whitespace -> rejoin with U+2581 prefixes),
 * then Viterbi over pieces. A maximal run of unknown characters collapses into a
 * single raw-substring piece, which MarianVocab maps to <unk>.
 *
 * Iterates UTF-16 chars: exact for all BMP text (Latin + Greek, i.e. every real
 * input). For non-BMP input (emoji) the char-based path still yields <unk>
 * tokens, matching sentencepiece's token ids.
 *
 * Pure Kotlin (no Android deps) so it is unit-testable on the JVM.
 */
class UnigramTokenizer(spmExportJson: String) {

    private val scores: HashMap<String, Float>
    private val unkScore: Float
    private val maxPieceLen: Int

    init {
        val root = Json.parseToJsonElement(spmExportJson).jsonObject
        require(root["model"]?.jsonPrimitive?.content == "unigram") {
            "expected a unigram model, got ${root["model"]}"
        }
        val piecesArray = root["pieces"]!!.jsonArray
        val sc = HashMap<String, Float>(piecesArray.size * 2)
        var min = Float.POSITIVE_INFINITY
        var maxLen = 0
        for (el in piecesArray) {
            val arr = el.jsonArray
            val piece = arr[0].jsonPrimitive.content
            val score = arr[1].jsonPrimitive.content.toFloat()
            if (piece == "<unk>" || piece == "<s>" || piece == "</s>") continue
            sc[piece] = score
            if (score < min) min = score
            if (piece.length > maxLen) maxLen = piece.length
        }
        scores = sc
        unkScore = min - K_UNK_PENALTY
        maxPieceLen = maxLen
    }

    companion object {
        /** U+2581 word-prefix symbol used by Marian/SentencePiece. */
        const val SPACE = '\u2581'
        private const val K_UNK_PENALTY = 10.0f

        /** Unicode whitespace + spaces; close to Python str.split() semantics. */
        private val WHITESPACE = Regex("[\\p{Z}\\s]+")
    }

    /** NFKC -> split on whitespace -> rejoin with a leading + inter-word U+2581. */
    fun normalize(text: String): String {
        val nfkc = Normalizer.normalize(text, Normalizer.Form.NFKC)
        val words = WHITESPACE.split(nfkc).filter { it.isNotEmpty() }
        if (words.isEmpty()) return ""
        val sep = SPACE.toString()
        return sep + words.joinToString(sep)
    }

    /** Segmented piece strings; OOV runs are returned as raw substrings. */
    fun encodePieces(text: String): List<String> {
        val norm = normalize(text)
        if (norm.isEmpty()) return emptyList()
        val chars = norm.toCharArray()
        val n = chars.size
        val negInf = Float.NEGATIVE_INFINITY
        val best = FloatArray(n + 1) { negInf } // best path score covering [0, i)
        best[0] = 0f
        val back = IntArray(n + 1) { -1 } // start position of best path ending at i
        val backId = arrayOfNulls<String>(n + 1)
        val backUnk = BooleanArray(n + 1) // true when backId is an unk-run piece
        val maxLen = maxPieceLen

        for (s in 0 until n) {
            if (best[s] == negInf) continue
            val base = best[s]
            var hasSingle = false
            val upper = minOf(s + maxLen, n)
            for (e in s + 1..upper) {
                val sub = String(chars, s, e - s)
                val sc = scores[sub] ?: continue
                val cand = base + sc
                if (back[e] == -1 || cand > best[e]) {
                    best[e] = cand
                    back[e] = s
                    backId[e] = sub
                    backUnk[e] = false
                }
                if (e - s == 1) hasSingle = true
            }
            if (!hasSingle) {
                // no single-codepoint piece here -> unk covers this character
                val cand = base + unkScore
                if (back[s + 1] == -1 || cand > best[s + 1]) {
                    best[s + 1] = cand
                    back[s + 1] = s
                    backId[s + 1] = String(chars, s, 1)
                    backUnk[s + 1] = true
                }
            }
        }

        val out = ArrayList<String>(n)
        val outUnk = ArrayList<Boolean>(n)
        var e = n
        while (e > 0) {
            out.add(backId[e]!!)
            outUnk.add(backUnk[e])
            e = back[e]
        }
        out.reverse()
        outUnk.reverse()

        // Merge adjacent unk tokens into one raw-substring piece (sentencepiece
        // emits a single unk per maximal OOV run).
        val merged = ArrayList<String>(out.size)
        var prevUnk = false
        for (i in out.indices) {
            val piece = out[i]
            if (outUnk[i] && prevUnk && merged.isNotEmpty()) {
                merged[merged.size - 1] += piece
            } else {
                merged.add(piece)
            }
            prevUnk = outUnk[i]
        }
        return merged
    }

    /**
     * pieces -> vocab ids with eos appended, exactly like the desktop spike:
     * `[vocab.get(piece, unk) for piece in pieces] + [eos]`.
     */
    fun encode(text: String, vocab: MarianVocab): LongArray {
        val pieces = encodePieces(text)
        val ids = ArrayList<Int>(pieces.size + 1)
        for (p in pieces) ids.add(vocab.pieceToId[p] ?: vocab.unkId)
        ids.add(vocab.eosId)
        return LongArray(ids.size) { ids[it].toLong() }
    }
}