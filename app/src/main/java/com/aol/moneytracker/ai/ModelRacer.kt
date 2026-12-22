package com.aol.moneytracker.ai

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import android.util.Log
import org.json.JSONArray

/** How fast each model has been, and which ones failed lately, so the likely winner starts first. */
internal object ModelStats {
    private const val FailureCooldownMs = 60_000L
    private const val Alpha = 0.4

    private val latency = ConcurrentHashMap<String, Double>()
    private val failedAt = ConcurrentHashMap<String, Long>()

    fun key(c: AiSettings.Config) = "${c.baseUrl}|${c.model}"

    fun won(c: AiSettings.Config, ms: Long) {
        latency.merge(key(c), ms.toDouble()) { old, new -> old * (1 - Alpha) + new * Alpha }
        failedAt.remove(key(c))
    }

    fun failed(c: AiSettings.Config) {
        failedAt[key(c)] = System.currentTimeMillis()
    }

    fun latencyOf(c: AiSettings.Config): Double? = latency[key(c)]

    /** Known fast models first, unknown ones in the order they were listed, recent failures last. */
    fun ordered(models: List<AiSettings.Config>): List<AiSettings.Config> {
        val now = System.currentTimeMillis()
        fun score(c: AiSettings.Config): Double {
            val failed = failedAt[key(c)]?.let { now - it < FailureCooldownMs } == true
            return (latency[key(c)] ?: 1.0e8) + if (failed) 1.0e12 else 0.0
        }
        return models.sortedBy { score(it) } // stable: listed order breaks ties
    }

    fun clear() {
        latency.clear()
        failedAt.clear()
    }
}

/**
 * Asks several models at once and keeps the first one that starts answering.
 *
 * The fastest model known so far starts immediately. Each next model joins when the one before it
 * has said nothing for a moment (or has failed), which is almost as quick as starting them all
 * together but rarely pays for more than one request. The first model to produce a word or a tool
 * call wins; the others are cancelled and their connections closed. Later rounds of the same
 * question (after a tool ran) try the winner first.
 */
class ModelRacer(private val models: List<AiSettings.Config>) {

    private var winner: AiSettings.Config? = null

    /** Which model is answering, once there is one. */
    val answering: AiSettings.Config? get() = winner

    suspend fun complete(
        messages: JSONArray,
        tools: JSONArray?,
        onToolCall: (name: String) -> Unit = {},
        onText: (String) -> Unit
    ): LlmTurn {
        if (models.isEmpty()) throw LlmException("Belum ada model AI yang siap.")
        val order = winner?.let { w -> listOf(w) + models.filter { it != w } } ?: ModelStats.ordered(models)
        if (order.size == 1) {
            winner = order[0]
            return LlmClient(order[0]).complete(messages, tools, onToolCall, onText)
        }

        // Losers must not hold this call up while a stuck connection winds down, so the attempts live in
        // their own scope that is cancelled, not joined.
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val owner = AtomicInteger(NoOwner)
        val result = CompletableDeferred<LlmTurn>()
        val attempts = CopyOnWriteArrayList<Pair<Int, Job>>()
        val failures = CopyOnWriteArrayList<Exception>()
        val failureCount = AtomicInteger(0)
        val wake = Channel<Unit>(Channel.CONFLATED)
        val startedAt = LongArray(order.size)

        // The first word or tool call makes an attempt the winner; how long it took feeds the ordering.
        fun claim(i: Int): Boolean {
            if (owner.get() == i) return true
            if (!owner.compareAndSet(NoOwner, i)) return false
            winner = order[i]
            val took = (System.nanoTime() - startedAt[i]) / 1_000_000
            Log.d(Tag, "winner ${order[i].model} after ${took}ms")
            ModelStats.won(order[i], took)
            attempts.forEach { (j, job) -> if (j != i) job.cancel() }
            wake.trySend(Unit)
            return true
        }

        fun launchAttempt(i: Int) {
            val model = order[i]
            startedAt[i] = System.nanoTime()
            Log.d(Tag, "start ${model.model}")
            val job = scope.launch {
                try {
                    // A gateway hiccup (502, 503, 429) usually clears in a moment: try again before giving up.
                    var tries = 0
                    val turn = run {
                        while (true) {
                            try {
                                return@run LlmClient(model).complete(
                                    messages = messages,
                                    tools = tools,
                                    onToolCall = { name -> if (claim(i)) onToolCall(name) },
                                    onText = { piece -> if (claim(i)) onText(piece) }
                                )
                            } catch (e: LlmException) {
                                // Once words were shown the answer cannot start over.
                                if (!e.transient || tries >= 2 || owner.get() == i) throw e
                                tries++
                                Log.w(Tag, "${model.model} retry $tries: ${e.message}")
                                kotlinx.coroutines.delay(600L * tries)
                            }
                        }
                        @Suppress("UNREACHABLE_CODE")
                        error("unreachable")
                    }
                    // A server that ignores streaming answers all at once, with no word before the end.
                    if (claim(i)) result.complete(turn)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(Tag, "${model.model} failed: ${e.message}")
                    ModelStats.failed(model)
                    if (owner.get() == i) {
                        result.completeExceptionally(e)
                    } else {
                        failures.add(e)
                        if (failureCount.incrementAndGet() == order.size) result.completeExceptionally(combine(failures))
                        wake.trySend(Unit)
                    }
                }
            }
            attempts.add(i to job)
            // If someone won while this was being launched, this one was never cancelled.
            if (owner.get() != NoOwner && owner.get() != i) job.cancel()
        }

        try {
            for (i in order.indices) {
                if (owner.get() != NoOwner || result.isCompleted) break
                launchAttempt(i)
                if (i < order.lastIndex) {
                    val patience = staggerFor(order[i])
                    withTimeoutOrNull(patience) { wake.receive() }
                }
            }
            return result.await()
        } finally {
            wake.close()
            scope.cancel()
        }
    }

    private fun combine(failures: List<Exception>): LlmException {
        // A refusal (bad key, bad model) is worth showing; plain network trouble falls back offline.
        val refusal = failures.firstOrNull { !(it is LlmException && it.isNetwork) }
        if (refusal != null) return refusal as? LlmException ?: LlmException(refusal.message ?: "AI gagal menjawab.")
        return LlmException("Tidak ada koneksi ke AI.", isNetwork = true)
    }

    /** How long a model gets to start answering before the next one joins in. */
    private fun staggerFor(model: AiSettings.Config): Long {
        val known = ModelStats.latencyOf(model) ?: return DefaultStaggerMs
        return (known * 1.4).toLong().coerceIn(MinStaggerMs, MaxStaggerMs)
    }

    private companion object {
        const val Tag = "ModelRacer"
        const val NoOwner = -1
        const val DefaultStaggerMs = 800L
        const val MinStaggerMs = 450L
        const val MaxStaggerMs = 1_600L
    }
}
