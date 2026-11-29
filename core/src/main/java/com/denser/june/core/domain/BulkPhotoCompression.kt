package com.denser.june.core.domain

import com.denser.june.core.media.compress.model.CompressionPreset
import kotlinx.coroutines.flow.Flow

enum class BulkPhotoCompressionPhase {
    IDLE,
    ENQUEUED,
    RUNNING,
    SUCCEEDED,
    FAILED,
    CANCELLED
}

data class BulkPhotoCompressionState(
    val phase: BulkPhotoCompressionPhase = BulkPhotoCompressionPhase.IDLE,
    val completed: Int = 0,
    val total: Int = 0,
    val compressed: Int = 0,
    val skipped: Int = 0,
    val failed: Int = 0,
    val failureMessage: String? = null
)

interface BulkPhotoCompressionManager {
    val state: Flow<BulkPhotoCompressionState>

    fun start(preset: CompressionPreset)

    fun cancel()
}

