# Monitor messaging and private study drafts

Status — proposed in draft PR 92

## Decision

Keep automated HNBGU digests in the existing server outbox. Claim one row at a time under a ten-minute lease. Only the current lease can finish a job. A failure backs off for up to ten attempts within 48 hours of enqueue. Claims stop while paused. This does not pause the owner security channel, manual notices or a request already in flight.

The inbox uses the original deterministic message ID. The Edge Function stores a digest-specific hash for each device accepted by FCM. A retry skips those hashes. A crash before saving a receipt can still cause a repeat. FCM acceptance does not prove display or reading. Successful inbox-only writes have their own count. Historical rows without an outcome remain unclassified.

The owner can pause either worker, retry recent failed digests, request study drafts, review or reject drafts and inspect recent actions. These are live controls with server authorization on every request. Do not store privileged drafts in shared offline caches. No client has direct access to these tables.

## Sources and limits

Automatic drafts use newly processed, validated official syllabus topics with a course and semester. One draft groups a subject and unit within a document revision. The worker takes two jobs per production ingestion cycle. It sends at most 40 topic entries for each job. If no AI key is configured the queue waits.

For a manual request, supply a direct HTTPS PDF under the university's public /sites/default/files/ path and an exact topic of 5 to 160 characters. The worker checks a text syllabus of up to 12 MiB, searching the first 40 pages. Scanned pages without selectable text need manual handling. The worker records a source digest and includes the matching page in the draft. It sends the topic to the AI provider. The PDF itself stays out of this generation request.

The model supplies explanations and practice questions from general knowledge. The syllabus establishes topic scope only. Review is private and never publishes. Copy verified material into the normal approved resource workflow. Treat changed course versions as separate evidence.

## Rollout and recovery

Apply the outbox migration and then 20261221000300_monitor_delivery_and_study_drafts.sql before deploying the matching send-notification function. Switch the monitor and Android client after server checks. Drain old workers first since legacy workers ignore leases and pause controls. Verify with an isolated audience before enabling production sends. Do not run CI fixtures on production.

To stop delivery or generation, pause that queue. Retain queue data and receipts when reverting software. Confirm the scheduler independently. A queued request will wait for a production run and the configured interval does not guarantee execution time.
