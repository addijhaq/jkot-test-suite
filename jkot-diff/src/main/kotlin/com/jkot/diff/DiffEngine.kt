package com.jkot.diff

import com.jkot.common.config.NoiseRules
import com.jkot.common.model.Diff
import com.jkot.common.model.DiffResult
import com.jkot.common.model.DiffStatus
import com.jkot.common.model.DiffType
import com.jkot.common.model.RecordedResponse

/**
 * Core diff engine that compares baseline (recorded) responses with
 * actual (replayed) responses and produces structured diff results.
 */
class DiffEngine(
    private val noiseRules: NoiseRules = NoiseRules(),
) {

    fun compare(
        sessionId: String,
        baseline: RecordedResponse,
        actual: RecordedResponse,
    ): DiffResult {
        val diffs = mutableListOf<Diff>()

        // 1. Compare status codes
        if (baseline.statusCode != actual.statusCode) {
            diffs.add(
                Diff(
                    path = "$.statusCode",
                    type = DiffType.CHANGED,
                    expected = baseline.statusCode.toString(),
                    actual = actual.statusCode.toString(),
                    noiseScore = 0f, // status code changes are always significant
                )
            )
        }

        // 2. Compare response bodies
        if (baseline.body != null && actual.body != null) {
            val bodyDiffs = compareBody(baseline, actual)
            diffs.addAll(bodyDiffs)
        } else if (baseline.body != actual.body) {
            diffs.add(
                Diff(
                    path = "$.body",
                    type = if (actual.body == null) DiffType.REMOVED else DiffType.ADDED,
                    expected = baseline.body,
                    actual = actual.body,
                )
            )
        }

        // 3. Determine overall status
        val status = when {
            diffs.isEmpty() -> DiffStatus.PASS
            diffs.all { it.noiseScore > 0.8f } -> DiffStatus.NOISE
            else -> DiffStatus.FAIL
        }

        return DiffResult(
            sessionId = sessionId,
            status = status,
            diffs = diffs,
            baselineResponse = baseline,
            actualResponse = actual,
        )
    }

    private fun compareBody(baseline: RecordedResponse, actual: RecordedResponse): List<Diff> {
        val isJson = baseline.contentType?.contains("json") == true ||
            actual.contentType?.contains("json") == true

        return if (isJson) {
            compareJsonBodies(baseline.body!!, actual.body!!)
        } else {
            comparePlainBodies(baseline.body!!, actual.body!!)
        }
    }

    private fun compareJsonBodies(expected: String, actual: String): List<Diff> {
        // TODO: Implement JSON structural diff using zjsonpatch
        // This will:
        // 1. Parse both JSON strings
        // 2. Compute RFC 6902 JSON Patch
        // 3. Convert patches to Diff objects
        // 4. Apply noise scoring based on noiseRules
        if (expected == actual) return emptyList()

        return listOf(
            Diff(
                path = "$.body",
                type = DiffType.CHANGED,
                expected = expected.take(200),
                actual = actual.take(200),
            )
        )
    }

    private fun comparePlainBodies(expected: String, actual: String): List<Diff> {
        if (expected == actual) return emptyList()

        return listOf(
            Diff(
                path = "$.body",
                type = DiffType.CHANGED,
                expected = expected.take(200),
                actual = actual.take(200),
            )
        )
    }
}
