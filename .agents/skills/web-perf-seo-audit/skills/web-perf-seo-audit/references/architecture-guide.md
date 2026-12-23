# Clean Architecture & Database Scalability Guide

A guide for software engineers and architects on structuring scalable, maintainable backends with zero database query bottlenecks.

---

## 1. Clean Architecture & Separation of Concerns

Clean architecture isolates enterprise business rules from frameworks, databases, and UI components.

```
       ┌────────────────────────────────────────┐
       │   Presentation (Controllers, CLI, UI)  │
       └───────────────────┬────────────────────┘
                           │ (Calls Use Cases)
                           ▼
       ┌────────────────────────────────────────┐
       │    Application Layer (Use Cases)       │
       └───────────────────┬────────────────────┘
                           │ (Orchestrates)
                           ▼
       ┌────────────────────────────────────────┐
       │      Domain Layer (Core Entities)      │
       └───────────────────▲────────────────────┘
                           │ (Implements Ports)
       ┌───────────────────┴────────────────────┐
       │ Infrastructure (DB, Redis, HTTP APIs)  │
       └────────────────────────────────────────┘
```

### 1.1 Decomposing Logic & Single Responsibility
- Avoid 500-line controller or service methods.
- Keep each class or function strictly responsible for one business operation.
- Implement the **Repository Pattern** to decouple business logic from the database ORM or driver.

---

## 2. Database Optimization Playbook

### 2.1 Indexing Strategies
1. **Single-Column Index**: Place on columns heavily queried with exact matches or range filters (`WHERE user_id = ?` or `WHERE status = 'active'`).
2. **Composite Index**: When querying on multiple columns (`WHERE tenant_id = ? AND status = ? ORDER BY created_at DESC`).
   - Order of columns in composite index matters: **Equality first, range second, sort order last**.
3. **Partial / Filtered Index**: When only a subset of data is queried frequently:
   ```sql
   CREATE INDEX idx_unprocessed_orders ON orders (created_at) WHERE status = 'PENDING';
   ```

### 2.2 Eliminating N+1 Query Cascades
An N+1 problem occurs when fetching 1 collection of N records, and then performing 1 additional query for each record in a loop:

```typescript
// ANTI-PATTERN (N+1 Queries executed)
async function getRecentArticlesBad() {
  const articles = await db.query('SELECT * FROM articles LIMIT 20');
  for (const article of articles) {
    // 20 individual queries dispatched sequentially!
    article.author = await db.query('SELECT * FROM users WHERE id = ?', [article.author_id]);
  }
  return articles;
}

// OPTIMIZED (2 Queries Total / Single Batch Round-trip)
async function getRecentArticlesGood() {
  const articles = await db.query('SELECT * FROM articles LIMIT 20');
  const authorIds = [...new Set(articles.map(a => a.author_id))];
  const authors = await db.query('SELECT * FROM users WHERE id IN (?)', [authorIds]);
  const authorMap = new Map(authors.map(u => [u.id, u]));

  return articles.map(a => ({
    ...a,
    author: authorMap.get(a.author_id)
  }));
}
```

### 2.3 Connection Pooling Architecture
Direct database connections are heavy (each connection spawns process/memory overhead in PostgreSQL/MySQL).
- Use a pooler like **PgBouncer** in transaction pooling mode.
- Set application-side pool limits:
  `max_connections = (CPU cores * 2) + disk_spindles`
- Never open a new database connection per incoming HTTP request.

---

## 3. Caching & Compute Offloading

### 3.1 Caching Hierarchy
1. **L1 In-Memory Cache (Process memory)**: Ultra-fast (< 1ms), LRU eviction for hottest read-only tokens or configuration.
2. **L2 Distributed Cache (Redis / Memcached)**: Fast (1–5ms), shared across all application cluster nodes with explicit TTL and cache invalidation hooks.
3. **L3 Database Read Replicas**: Direct query routing for cache-miss read operations.

### 3.2 Memoization of Expensive Operations
Cache CPU-intensive calculations (e.g. PDF generation, analytics rollups, cryptographic verifications):
```typescript
import Redis from 'ioredis';
const redis = new Redis();

export async function getCachedCalculation<T>(
  key: string,
  ttlSeconds: number,
  computeFn: () => Promise<T>
): Promise<T> {
  const cached = await redis.get(key);
  if (cached) return JSON.parse(cached);

  const result = await computeFn();
  await redis.set(key, JSON.stringify(result), 'EX', ttlSeconds);
  return result;
}
```

---

## 4. Load Balancing & Payload Compression

### 4.1 Load Balancing Strategy
- Place an Nginx / HAProxy / AWS ALB in front of application instances.
- Configure round-robin or least-connections distribution.
- Implement active health checks on `/healthz`.

### 4.2 API Payload Compression
- Enable Brotli (`br`) and Gzip on the reverse proxy for all MIME types:
  `application/json`, `text/html`, `text/css`, `application/javascript`.
- Brotli level 4–6 provides optimal compression ratio vs CPU overhead for dynamic payloads.
