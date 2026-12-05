package io.github.masgzy.miuixdetector.engine

/**
 * Aho-Corasick pattern automaton over raw bytes, built once per process from
 * [Signatures.allPatterns] and shared by every scan session.
 *
 * The classic goto/fail/output structure is resolved into a flat full-DFA table
 * (`dfa[state * 256 + byte]`), so a scan pass costs one array lookup per byte with
 * no per-state indirection. Sessions are allocation-free apart from their fixed
 * buffers, which lets [feed] stream a file in MiB-sized chunks without re-scanning
 * chunk boundaries: [prev] keeps the last 5 fed bytes so the const/32 opcode
 * check for 4-byte key literals works across chunk seams.
 */
class PatternAutomaton private constructor(
    private val dfa: IntArray,
    private val outputs: Array<IntArray?>,
    internal val isKey: BooleanArray,
    internal val keyValues: IntArray,
    val patternCount: Int,
) {

    inner class Session {
        private var state = 0
        private var fed = 0L
        private val prev = ByteArray(5)
        internal val patternCounts = IntArray(patternCount)
        internal val matchedKeys = HashSet<Int>()

        fun reset() {
            state = 0
            fed = 0
            prev.fill(0)
            patternCounts.fill(0)
            matchedKeys.clear()
        }

        /**
         * Feeds `data[from, to)` into the automaton. For key patterns (4-byte
         * literals) the byte 5 positions before the match end must be the const/32
         * opcode (0x14), read from [prev] when the match started in an earlier chunk.
         */
        fun feed(data: ByteArray, from: Int, to: Int) {
            if (from >= to) return
            var s = state
            var i = from
            while (i < to) {
                val next = dfa[(s shl 8) + (data[i].toInt() and 0xFF)]
                outputs[next]?.let { hits ->
                    for (p in hits) {
                        if (isKey[p]) {
                            val back = i - from
                            val op = if (fed + back >= 5) {
                                val idx = i - 5
                                (if (idx >= from) data[idx].toInt() else prev[back].toInt()) and 0xFF
                            } else -1
                            if (op == 0x14) matchedKeys.add(keyValues[p])
                        } else {
                            patternCounts[p]++
                        }
                    }
                }
                s = next
                i++
            }
            state = s
            val n = to - from
            if (n >= 5) {
                System.arraycopy(data, to - 5, prev, 0, 5)
            } else {
                val keep = 5 - n
                System.arraycopy(prev, n, prev, 0, keep)
                System.arraycopy(data, from, prev, keep, n)
            }
            fed += n
        }
    }

    fun session(): Session = Session()

    companion object {
        /** Builds the flattened automaton for [patterns]. */
        fun build(patterns: List<Signatures.Pattern>): PatternAutomaton {
            val bytes = patterns.map { it.bytes }
            val goto_ = ArrayList<IntArray>()
            val fail = ArrayList<Int>()
            val out = ArrayList<MutableList<Int>?>()

            fun newNode(): Int {
                goto_.add(IntArray(256) { -1 })
                fail.add(0)
                out.add(null)
                return goto_.size - 1
            }

            newNode()
            bytes.forEachIndexed { index, pattern ->
                var s = 0
                for (b in pattern) {
                    val c = b.toInt() and 0xFF
                    var t = goto_[s][c]
                    if (t == -1) {
                        t = newNode()
                        goto_[s][c] = t
                    }
                    s = t
                }
                (out.getOrNull(s) ?: mutableListOf<Int>().also { out[s] = it }).add(index)
            }

            val queue = ArrayDeque<Int>()
            for (c in 0 until 256) {
                val t = goto_[0][c]
                if (t != -1) queue.add(t)
            }
            while (queue.isNotEmpty()) {
                val s = queue.removeFirst()
                for (c in 0 until 256) {
                    val t = goto_[s][c]
                    if (t == -1) continue
                    var f = fail[s]
                    while (f != 0 && goto_[f][c] == -1) f = fail[f]
                    val nxt = if (goto_[f][c] == -1 || goto_[f][c] == t) 0 else goto_[f][c]
                    fail[t] = nxt
                    out[nxt]?.let { inherited ->
                        (out.getOrNull(t) ?: mutableListOf<Int>().also { out[t] = it }).addAll(inherited)
                    }
                    queue.add(t)
                }
            }

            // Flatten: resolve fail transitions into a complete DFA table.
            val dfa = IntArray(goto_.size shl 8)
            for (s in goto_.indices) {
                val base = s shl 8
                for (c in 0 until 256) {
                    val t = goto_[s][c]
                    dfa[base + c] = if (t != -1) t
                    else if (s == 0) 0
                    else dfa[(fail[s] shl 8) + c]
                }
            }

            val isKey = BooleanArray(patterns.size)
            val keyValues = IntArray(patterns.size)
            patterns.forEachIndexed { index, pattern ->
                if (pattern.keyName != null) {
                    isKey[index] = true
                    keyValues[index] = keyIntOf(pattern.bytes)
                }
            }

            val outputs = Array(goto_.size) { out.getOrNull(it)?.toIntArray() }
            return PatternAutomaton(dfa, outputs, isKey, keyValues, patterns.size)
        }

        private fun keyIntOf(bytes: ByteArray): Int {
            require(bytes.size == 4) { "key pattern must be 4 bytes" }
            return (bytes[0].toInt() and 0xFF) or
                ((bytes[1].toInt() and 0xFF) shl 8) or
                ((bytes[2].toInt() and 0xFF) shl 16) or
                ((bytes[3].toInt() and 0xFF) shl 24)
        }
    }
}
