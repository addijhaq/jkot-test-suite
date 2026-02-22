# JKOT — Java/Kotlin Observational Testing Suite

## Vision

**"Meticulous.ai, but for Java backend applications."**

Meticulous.ai records real user sessions in production, replays them against new frontend code with mocked backends, and detects visual regressions — all without developers writing a single test. JKOT applies this same philosophy to **Java backend services**: record production traffic and all external dependency interactions, replay requests against new code with dependencies mocked, diff the responses, and surface regressions automatically in CI/CD.

---

## Problem Statement

Backend regression testing is painful:

1. **Writing tests is slow** — developers spend significant time writing integration tests that still miss edge cases real users hit
2. **Test data is fake** — hand-crafted fixtures don't represent real production complexity (nested objects, Unicode, edge-case values)
3. **External dependencies are hard to mock** — databases, caches, third-party APIs, and message queues all need careful stubbing
4. **Test suites rot** — as code evolves, tests break for non-regression reasons (schema changes, renamed fields), creating maintenance burden
5. **Coverage gaps** — even well-tested codebases miss the long tail of production request patterns

---

## Core Concept

```
┌─────────────────────────────────────────────────────────────┐
│                    PRODUCTION / STAGING                       │
│                                                               │
│   ┌─────────┐    ┌──────────────┐    ┌──────────────────┐   │
│   │  Client  │───▶│  Java App +  │───▶│  External Deps   │   │
│   │ Request  │    │  JKOT Agent  │    │  (DB, Redis,     │   │
│   └─────────┘    │              │    │   HTTP, MQ)      │   │
│                   │  Records:    │    └──────────────────┘   │
│                   │  • Request   │              │             │
│                   │  • Response  │              │             │
│                   │  • All dep   │◀─────────────┘             │
│                   │    calls +   │                             │
│                   │    responses │                             │
│                   └──────┬───────┘                             │
│                          │                                     │
│                    ┌─────▼──────┐                              │
│                    │   JKOT     │                              │
│                    │  Storage   │                              │
│                    └────────────┘                              │
└─────────────────────────────────────────────────────────────┘

┌─────────────────────────────────────────────────────────────┐
│                    CI / TEST ENVIRONMENT                      │
│                                                               │
│   ┌────────────┐    ┌──────────────┐                         │
│   │  Recorded   │───▶│  Java App    │──X  No real deps hit   │
│   │  Request    │    │  (new code)  │                         │
│   └────────────┘    │  + JKOT      │                         │
│                      │  Replay      │                         │
│                      │  Agent       │─── Mocked deps return   │
│                      │              │    recorded responses    │
│   ┌────────────┐    └──────┬───────┘                         │
│   │  Recorded   │           │                                 │
│   │  Response   │◀──compare─┘                                 │
│   │  (baseline) │     │                                       │
│   └────────────┘     ▼                                       │
│                 ┌──────────┐    ┌─────────────┐              │
│                 │   Diff   │───▶│  PR Comment  │              │
│                 │  Engine  │    │  / Report    │              │
│                 └──────────┘    └─────────────┘              │
└─────────────────────────────────────────────────────────────┘
```

---

## Architecture Overview

JKOT consists of **6 major components**:

### 1. Recording Agent (`jkot-agent`)
A **Java Agent** (using ByteBuddy) that attaches to running JVM applications and records:
- Incoming HTTP requests and responses (headers, body, status)
- Outgoing dependency calls and their responses:
  - JDBC / database queries + results
  - Redis commands + responses
  - HTTP client calls (RestTemplate, OkHttp, Apache HttpClient, Java HttpClient)
  - Message queue publish/consume (Kafka, RabbitMQ)
  - gRPC calls
- Thread-local context propagation (including async handoffs)
- Timestamps, execution order, and call chain correlation

**Key design decisions:**
- **Non-intrusive**: Zero code changes to the target application
- **ByteBuddy-based**: Proven library used by OpenTelemetry, Elastic APM, and AREX
- **ClassLoader isolation**: Agent dependencies are isolated to avoid conflicts
- **Sampling**: Configurable recording rate to minimize production overhead (target < 5% CPU/latency impact)
- **Async-aware**: Wraps Runnable/Callable/CompletableFuture to maintain call chain across threads

### 2. Storage Service (`jkot-storage`)
Stores recorded sessions with efficient retrieval:
- **Session**: A complete recorded request-response cycle including all dependency interactions
- **Session Set**: A curated collection of sessions covering a specific code path or feature

**Storage model:**
```
Session {
  id: UUID
  recordedAt: Instant
  appVersion: String          // git SHA or app version
  entrypoint: String          // e.g., "POST /api/orders"

  request: RecordedRequest {
    method: String
    path: String
    headers: Map<String, List<String>>
    queryParams: Map<String, List<String>>
    body: ByteArray
    contentType: String
  }

  response: RecordedResponse {
    statusCode: Int
    headers: Map<String, List<String>>
    body: ByteArray
    contentType: String
  }

  dependencyCalls: List<DependencyCall> {
    sequence: Int              // execution order
    type: DependencyType       // JDBC, REDIS, HTTP, KAFKA, GRPC
    target: String             // e.g., "users-db", "payments-api"
    request: ByteArray         // serialized outgoing call
    response: ByteArray        // serialized response
    durationMs: Long
    threadName: String
  }

  metadata: SessionMetadata {
    codePaths: Set<String>     // classes/methods exercised
    recordDurationMs: Long
    agentVersion: String
  }
}
```

**Storage backends** (pluggable):
- PostgreSQL (default) — for structured querying
- S3-compatible object store — for large request/response bodies
- Local filesystem — for development

### 3. Replay Engine (`jkot-replay`)
Replays recorded sessions against a new version of the application:

1. **Starts the target application** with the JKOT agent in **replay mode**
2. **Sends the recorded request** to the application
3. **Intercepts all dependency calls** and returns the recorded responses (mock mode)
4. **Captures the new response** from the application
5. **Passes both responses** (recorded baseline vs. new) to the diff engine

**Replay modes:**
- **Full mock**: All dependencies are mocked from recordings (default, side-effect-free)
- **Selective mock**: Some dependencies are live, others mocked (for testing specific integrations)
- **Live replay**: No mocking, real dependencies hit (for staging environments with disposable data)

**Determinism features:**
- **Time mocking**: Injects a controllable clock so `Instant.now()`, `System.currentTimeMillis()`, etc. return the recorded timestamp
- **UUID mocking**: Controls random UUID generation for deterministic output
- **Random mocking**: Seeds `Random`/`SecureRandom` for reproducible results
- **Thread scheduling hints**: Best-effort ordering to match original execution order

### 4. Diff Engine (`jkot-diff`)
Compares the recorded (baseline) response with the replayed (new) response:

**Diff strategies:**
- **Structural JSON diff**: Deep comparison of JSON response bodies with path-aware diffing
- **Status code comparison**: Detect changed HTTP status codes
- **Header diff**: Compare response headers (configurable allow-list)
- **Body diff for non-JSON**: XML diff, plain text diff, binary hash comparison

**Noise reduction** (critical for usability):
- **Dynamic field exclusion**: Auto-detect and ignore fields that always change (timestamps, request IDs, UUIDs, nonces)
- **Configurable ignore rules**: User-defined JSON paths to exclude (e.g., `$.metadata.generatedAt`)
- **Semantic comparison**: Numeric tolerance (e.g., floating point), date format normalization
- **Order-insensitive array comparison**: Option to compare arrays as sets when order doesn't matter

**Diff output:**
```
DiffResult {
  sessionId: UUID
  status: PASS | FAIL | NOISE
  diffs: List<Diff> {
    path: String           // e.g., "$.orders[0].total"
    type: ADDED | REMOVED | CHANGED
    expected: Any?
    actual: Any?
    noiseScore: Float      // 0.0 = definitely a real change, 1.0 = definitely noise
  }
  baselineResponse: RecordedResponse
  actualResponse: RecordedResponse
}
```

### 5. CI/CD Integration (`jkot-ci`)
Integrates into the development workflow:

**GitHub Integration:**
- **PR-triggered**: On pull request, automatically select relevant sessions and run replay
- **Session selection**: Use code change analysis (git diff) to identify which recorded sessions exercise changed code paths
- **PR comment**: Post a summary of regression results directly on the PR
- **Status check**: Report pass/fail as a GitHub check

**PR comment format:**
```
## JKOT Regression Report

✅ 847 sessions replayed — 843 passed, 0 failed, 4 noise (auto-ignored)

### Failures
(none)

### Changed Responses (Expected)
| Endpoint | Change | Details |
|----------|--------|---------|
| `POST /api/orders` | New field added | `$.estimatedDelivery` added in response |
| `GET /api/users/{id}` | Field renamed | `$.name` → `$.fullName` |

> 4 sessions had timestamp-only diffs (auto-classified as noise)
```

**Supported CI systems:**
- GitHub Actions (first-class)
- GitLab CI
- Jenkins
- Generic CLI (works anywhere)

### 6. Dashboard & API (`jkot-dashboard`)
Web UI and REST API for managing JKOT:

- **Session browser**: View, search, and filter recorded sessions
- **Replay results**: Inspect diffs, approve expected changes, mark false positives
- **Configuration**: Set noise rules, ignore paths, sampling rates
- **Coverage map**: Visualize which endpoints/code paths have recorded sessions
- **Health**: Agent status, recording rates, storage usage

---

## Technology Stack

| Component | Technology | Rationale |
|-----------|-----------|-----------|
| **Language** | Kotlin | Concise, null-safe, coroutines for async, excellent Java interop |
| **Build** | Gradle (Kotlin DSL) | Standard for Kotlin/JVM projects |
| **Agent bytecode** | ByteBuddy | Industry standard (used by OTel, Elastic, AREX), excellent API |
| **Agent packaging** | `java.lang.instrument` | Standard JVM agent mechanism (`-javaagent:`) |
| **HTTP framework** | Ktor | Kotlin-native, lightweight, coroutine-based |
| **Serialization** | kotlinx.serialization | Kotlin-native, fast, multiformat (JSON, Protobuf, CBOR) |
| **Storage** | Exposed (Kotlin SQL) + PostgreSQL | Type-safe SQL DSL, great Kotlin integration |
| **Object storage** | S3-compatible (MinIO for dev) | For large payloads, standard API |
| **Diff engine** | Custom + zjsonpatch | RFC 6902 JSON Patch, well-tested |
| **CI integration** | GitHub API (via Ktor client) | Direct API calls, no heavy dependencies |
| **Dashboard** | Ktor + HTMX or React | Lightweight server-rendered or SPA |
| **Testing** | JUnit 5, Kotest, Testcontainers | Standard Kotlin testing stack |
| **Containers** | Docker, Docker Compose | For local dev and deployment |

---

## Module Structure

```
jkot-test-suite/
├── build.gradle.kts                  # Root build file
├── settings.gradle.kts               # Multi-module settings
├── gradle/
│   └── libs.versions.toml            # Version catalog
│
├── jkot-common/                      # Shared types and utilities
│   └── src/main/kotlin/
│       └── com/jkot/common/
│           ├── model/                # Session, Request, Response, DependencyCall
│           ├── serialization/        # Serializers
│           └── config/               # Shared configuration
│
├── jkot-agent/                       # Java Agent (recording + replay)
│   └── src/main/kotlin/
│       └── com/jkot/agent/
│           ├── JkotAgent.kt          # Agent premain/agentmain entry
│           ├── config/               # Agent configuration
│           ├── recording/            # Recording mode logic
│           │   ├── interceptors/     # ByteBuddy interceptors per framework
│           │   │   ├── servlet/      # Servlet/Spring MVC
│           │   │   ├── jdbc/         # JDBC drivers
│           │   │   ├── redis/        # Jedis, Lettuce
│           │   │   ├── httpclient/   # Apache, OkHttp, Java HttpClient
│           │   │   ├── kafka/        # Kafka producer/consumer
│           │   │   └── grpc/         # gRPC stubs
│           │   ├── context/          # Thread-local + async context propagation
│           │   └── transport/        # Send recordings to storage service
│           ├── replay/               # Replay/mock mode logic
│           │   ├── MockInjector.kt   # Intercept deps and return recorded data
│           │   └── determinism/      # Time, UUID, Random mocking
│           └── classloader/          # ClassLoader isolation
│
├── jkot-storage/                     # Storage service
│   └── src/main/kotlin/
│       └── com/jkot/storage/
│           ├── StorageApp.kt         # Ktor application entry
│           ├── api/                  # REST API routes
│           ├── db/                   # Database schema + repositories
│           ├── objectstore/          # S3/filesystem blob storage
│           └── indexing/             # Code path indexing for session selection
│
├── jkot-replay/                      # Replay orchestration engine
│   └── src/main/kotlin/
│       └── com/jkot/replay/
│           ├── ReplayEngine.kt       # Orchestrates replay runs
│           ├── AppLauncher.kt        # Start target app with agent in replay mode
│           ├── SessionSelector.kt    # Select sessions relevant to code changes
│           └── parallel/             # Parallel replay execution
│
├── jkot-diff/                        # Diff engine
│   └── src/main/kotlin/
│       └── com/jkot/diff/
│           ├── DiffEngine.kt         # Core diff orchestration
│           ├── json/                 # JSON structural diff
│           ├── noise/                # Noise detection + filtering
│           ├── rules/                # Configurable diff rules
│           └── report/               # Diff result formatting
│
├── jkot-ci/                          # CI/CD integration
│   └── src/main/kotlin/
│       └── com/jkot/ci/
│           ├── cli/                  # CLI entry point
│           ├── github/               # GitHub PR integration
│           ├── gitlab/               # GitLab MR integration
│           └── report/               # Report generation
│
├── jkot-dashboard/                   # Web dashboard
│   └── src/main/kotlin/
│       └── com/jkot/dashboard/
│           ├── DashboardApp.kt       # Ktor web app
│           ├── routes/               # Web routes
│           ├── templates/            # HTML templates
│           └── static/               # CSS, JS assets
│
├── jkot-gradle-plugin/               # Gradle plugin for easy integration
│   └── src/main/kotlin/
│       └── com/jkot/gradle/
│           └── JkotPlugin.kt         # `jkot { }` DSL in build.gradle
│
├── docker/
│   ├── docker-compose.yml            # Full local stack
│   ├── Dockerfile.storage            # Storage service image
│   ├── Dockerfile.dashboard          # Dashboard image
│   └── Dockerfile.replay             # Replay engine image
│
└── examples/
    ├── spring-boot-sample/           # Example Spring Boot app with JKOT
    └── ktor-sample/                  # Example Ktor app with JKOT
```

---

## Implementation Phases

### Phase 1: Foundation (Core Recording)
**Goal**: Record HTTP requests/responses from a Spring Boot app

1. Set up Gradle multi-module project with Kotlin DSL
2. Define core data models in `jkot-common`
3. Implement basic Java Agent bootstrap (`premain`) with ClassLoader isolation
4. Implement Servlet/Spring MVC request/response interceptor
5. Implement local file-based session storage (JSON)
6. Build a minimal CLI to inspect recorded sessions
7. Create a Spring Boot example app to test against

**Deliverable**: Attach `-javaagent:jkot-agent.jar` to a Spring Boot app, hit some endpoints, see recorded JSON files.

### Phase 2: Dependency Recording
**Goal**: Record external dependency calls alongside request/response

1. Implement JDBC interceptor (capture queries + results)
2. Implement Redis interceptor (Jedis/Lettuce)
3. Implement HTTP client interceptors (RestTemplate, OkHttp, Apache HttpClient)
4. Implement thread context propagation (correlate deps to parent request)
5. Implement async context propagation (Runnable, Callable, CompletableFuture)
6. Handle recording of request-scoped dependency call ordering

**Deliverable**: Each recorded session includes all dependency calls in order.

### Phase 3: Replay Engine
**Goal**: Replay recorded sessions with mocked dependencies

1. Implement agent replay mode (switch from record to mock)
2. Implement dependency mock injection (intercept and return recorded data)
3. Implement time mocking (`Instant.now()`, `System.currentTimeMillis()`)
4. Implement UUID/Random mocking for determinism
5. Build replay orchestrator that sends recorded requests and captures responses
6. Implement parallel replay across multiple sessions

**Deliverable**: Run `jkot replay --sessions ./recorded/ --target http://localhost:8080` and get new responses.

### Phase 4: Diff Engine
**Goal**: Compare baseline vs. replayed responses and identify regressions

1. Implement JSON structural diff (using zjsonpatch or custom)
2. Implement noise detection (auto-identify timestamp fields, UUIDs, etc.)
3. Implement configurable ignore rules (JSON path exclusions)
4. Implement diff result model and report formatting
5. Implement diff summary (pass/fail/noise counts)
6. Build CLI diff viewer

**Deliverable**: `jkot diff --baseline ./recorded/ --actual ./replayed/` outputs a clear regression report.

### Phase 5: Storage Service
**Goal**: Replace file-based storage with a proper service

1. Implement PostgreSQL schema for sessions
2. Implement storage REST API (Ktor)
3. Implement S3 blob storage for large payloads
4. Implement code path indexing (map sessions to code paths they exercise)
5. Implement session pruning and retention policies
6. Update agent to send recordings to storage service over HTTP

**Deliverable**: Centralized session storage with API.

### Phase 6: CI/CD Integration
**Goal**: Run JKOT automatically on pull requests

1. Implement session selection based on git diff (changed files → affected code paths → relevant sessions)
2. Implement GitHub Actions workflow
3. Implement GitHub PR comment posting (regression report)
4. Implement GitHub status check (pass/fail)
5. Build CLI for CI environments (`jkot ci run --pr 123`)
6. Support GitLab MR integration

**Deliverable**: Open a PR → JKOT runs → regression report posted as PR comment.

### Phase 7: Dashboard
**Goal**: Web UI for managing sessions, viewing results, configuring rules

1. Implement session browser (search, filter, paginate)
2. Implement replay result viewer with inline diffs
3. Implement noise rule configuration UI
4. Implement coverage visualization (which endpoints have recordings)
5. Implement agent health monitoring

**Deliverable**: `http://localhost:9090` — full dashboard.

### Phase 8: Advanced Features
**Goal**: Polish and production-readiness

1. Implement Kafka/RabbitMQ interceptors
2. Implement gRPC interceptors
3. Implement adaptive sampling (reduce recording under high load)
4. Implement session set curation (auto-select minimal session sets for maximum coverage)
5. Implement Gradle plugin for zero-config integration
6. Performance optimization and benchmarking
7. Documentation and examples

---

## Key Design Decisions & Trade-offs

### Why Kotlin over Java?
- **Coroutines**: Natural fit for the replay engine (parallel session replay, async I/O)
- **Null safety**: Reduces bugs in the core engine
- **Data classes**: Perfect for the many model types (Session, Request, DiffResult)
- **Extension functions**: Clean API for ByteBuddy interceptor DSL
- **100% Java interop**: The agent instruments Java bytecode seamlessly

### Why ByteBuddy over ASM?
- ByteBuddy provides a high-level API while ASM is low-level bytecode manipulation
- ByteBuddy is proven at scale (OpenTelemetry, Hibernate, Mockito, Elastic APM)
- Easier to write and maintain interceptors
- Built-in agent builder API

### Why not just use AREX?
AREX is the closest existing tool but JKOT differentiates by:
1. **Better noise reduction**: Automatic detection of dynamic fields, configurable rules
2. **PR-native workflow**: First-class GitHub/GitLab integration like Meticulous
3. **Intelligent session selection**: Only replay sessions that exercise changed code paths
4. **Self-maintaining**: Auto-retire stale sessions, auto-curate coverage-maximizing sets
5. **Kotlin-native**: Modern codebase, coroutines, better developer experience
6. **Simpler deployment**: Fewer services than AREX's full platform

### Recording overhead budget
- Target: < 3% latency increase, < 5% CPU increase, < 20MB metaspace
- Achieve via: sampling, async transport, efficient serialization (CBOR/Protobuf), lazy body capture

### Determinism approach
Full determinism in JVM backends is harder than in browsers (Meticulous controls Chromium). Our approach:
- Mock time, UUID, and Random — covers ~90% of non-determinism
- Noise detection in diff engine covers the remaining ~10%
- Do NOT attempt full thread scheduling control (too invasive, fragile)

---

## Supported Framework Matrix (Target)

| Category | Frameworks | Phase |
|----------|-----------|-------|
| **Web** | Spring MVC, Spring WebFlux, Ktor, JAX-RS | 1, 2+ |
| **Database** | JDBC (all drivers), JPA/Hibernate, Exposed | 2 |
| **Cache** | Redis (Jedis, Lettuce), Caffeine (record evictions) | 2 |
| **HTTP Clients** | RestTemplate, WebClient, OkHttp, Apache HttpClient, Java 11+ HttpClient | 2 |
| **Messaging** | Kafka (producer/consumer), RabbitMQ | 8 |
| **RPC** | gRPC | 8 |
| **Serialization** | Jackson, Gson, kotlinx.serialization | auto-detected |

---

## Example Usage

### 1. Attach agent to Spring Boot app (recording mode)
```bash
java -javaagent:jkot-agent.jar \
     -Djkot.mode=record \
     -Djkot.storage.url=http://localhost:8081 \
     -Djkot.sample.rate=0.1 \
     -jar my-spring-app.jar
```

### 2. Run replay from CLI
```bash
jkot replay \
  --storage-url http://localhost:8081 \
  --target-app ./my-spring-app.jar \
  --base-version abc123 \
  --head-version def456 \
  --parallelism 8
```

### 3. CI integration (GitHub Actions)
```yaml
- name: JKOT Regression Test
  uses: jkot/action@v1
  with:
    app-jar: build/libs/my-app.jar
    storage-url: ${{ secrets.JKOT_STORAGE_URL }}
    github-token: ${{ secrets.GITHUB_TOKEN }}
```

### 4. Gradle plugin
```kotlin
plugins {
    id("com.jkot.testing") version "0.1.0"
}

jkot {
    agent {
        sampleRate = 0.1
        storageUrl = "http://jkot-storage:8081"
    }
    replay {
        parallelism = 8
        noiseRules {
            ignorePaths("$.timestamp", "$.requestId", "$.traceId")
            numericTolerance(0.001)
        }
    }
}
```

---

## Risk & Mitigation

| Risk | Impact | Mitigation |
|------|--------|-----------|
| Agent causes production instability | Critical | Extensive testing, kill-switch flag, sampling, classloader isolation |
| Non-deterministic replay (flaky tests) | High | Time/UUID/Random mocking + noise detection in diff engine |
| Large recording volume overwhelms storage | Medium | Sampling, compression, retention policies, incremental body capture |
| Framework version incompatibility | Medium | Version-aware interceptors, graceful degradation, wide test matrix |
| Complex async code breaks context propagation | Medium | Comprehensive async wrapper coverage, manual annotation fallback |

---

## Success Metrics

1. **Zero-test coverage**: A Spring Boot app with 0 hand-written tests gets regression detection from production traffic
2. **< 3% overhead**: Recording agent adds less than 3% latency in production
3. **< 120s CI**: 1000 session replays complete within 2 minutes
4. **< 1% flake rate**: Noise detection keeps false positives under 1%
5. **PR integration**: Regression reports appear on PRs within the CI pipeline time
