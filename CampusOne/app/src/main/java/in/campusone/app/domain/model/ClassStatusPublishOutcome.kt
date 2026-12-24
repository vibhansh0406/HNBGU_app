package `in`.campusone.app.domain.model

/**
 * What happened when a CR tried to publish a class status change.
 * [QUEUED] means the edit was stored locally with `pendingSync = true` and
 * will be replayed when the device is back online.
 */
enum class ClassStatusPublishOutcome {
    PUBLISHED,
    QUEUED,
    FAILED,
}
