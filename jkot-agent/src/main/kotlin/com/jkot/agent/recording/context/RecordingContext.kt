package com.jkot.agent.recording.context

import com.jkot.common.model.DependencyCall
import com.jkot.common.model.RecordedRequest
import com.jkot.common.model.RecordedResponse
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/**
 * Thread-local context for tracking a single request's recording.
 *
 * Created when an incoming HTTP request is intercepted, and destroyed when the
 * response is sent. All dependency call interceptors read from this context to
 * correlate their recordings with the parent request.
 */
class RecordingContext(
    val sessionId: String = UUID.randomUUID().toString(),
    val startTimeMs: Long = System.currentTimeMillis(),
) {
    var request: RecordedRequest? = null
    var response: RecordedResponse? = null

    private val sequenceCounter = AtomicInteger(0)
    private val _dependencyCalls = CopyOnWriteArrayList<DependencyCall>()
    val dependencyCalls: List<DependencyCall> get() = _dependencyCalls.toList()

    fun nextSequence(): Int = sequenceCounter.incrementAndGet()

    fun addDependencyCall(call: DependencyCall) {
        _dependencyCalls.add(call)
    }

    fun elapsedMs(): Long = System.currentTimeMillis() - startTimeMs

    companion object {
        private val threadLocal = ThreadLocal<RecordingContext>()

        fun current(): RecordingContext? = threadLocal.get()

        fun start(): RecordingContext {
            val ctx = RecordingContext()
            threadLocal.set(ctx)
            return ctx
        }

        fun clear() {
            threadLocal.remove()
        }
    }
}
