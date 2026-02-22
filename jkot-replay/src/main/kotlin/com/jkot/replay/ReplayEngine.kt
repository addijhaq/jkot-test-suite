package com.jkot.replay

import com.jkot.common.model.RecordedResponse
import com.jkot.common.model.Session
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.slf4j.LoggerFactory

/**
 * Orchestrates replay of recorded sessions against a target application.
 *
 * The replay engine:
 * 1. Loads sessions from storage
 * 2. Starts the target application with the JKOT agent in replay mode
 * 3. Sends recorded requests to the target
 * 4. Collects new responses
 * 5. Pairs them with baselines for diffing
 */
class ReplayEngine(
    private val targetUrl: String,
    private val parallelism: Int = 4,
) {

    private val logger = LoggerFactory.getLogger(ReplayEngine::class.java)

    data class ReplayResult(
        val session: Session,
        val actualResponse: RecordedResponse,
        val durationMs: Long,
    )

    /**
     * Replay all given sessions against the target application.
     */
    suspend fun replayAll(sessions: List<Session>): List<ReplayResult> = coroutineScope {
        logger.info("Replaying {} sessions against {} (parallelism: {})", sessions.size, targetUrl, parallelism)

        val semaphore = kotlinx.coroutines.sync.Semaphore(parallelism)

        sessions.map { session ->
            async(Dispatchers.IO) {
                semaphore.acquire()
                try {
                    replayOne(session)
                } finally {
                    semaphore.release()
                }
            }
        }.awaitAll()
    }

    /**
     * Replay a single session.
     */
    private suspend fun replayOne(session: Session): ReplayResult {
        val startTime = System.currentTimeMillis()
        logger.debug("Replaying session {} ({})", session.id, session.entrypoint)

        // TODO: Implement actual HTTP request sending
        // 1. Build HTTP request from session.request
        // 2. Send to targetUrl
        // 3. Capture response
        // 4. Return ReplayResult

        val actualResponse = RecordedResponse(
            statusCode = 200,
            body = "{}",
            contentType = "application/json",
        )

        val elapsed = System.currentTimeMillis() - startTime
        return ReplayResult(session, actualResponse, elapsed)
    }
}
