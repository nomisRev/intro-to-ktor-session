# Ktor for Spring Boot developers

## Session proposal

A two-hour session for developers who build Spring Boot services in Kotlin and want more explicit behavior and stronger safety guarantees.

The session follows one small HTTP application, explaining which code runs when a request arrives, how plugins participate in processing it, and which guarantees are available to the handler. Spring concepts provide familiar reference points; the focus remains on Ktor rather than framework comparisons or architectural preferences.

Plugins are the thread connecting HTTP behavior to Ktor's mechanics. JSON provides the first concrete reason to look underneath the DSL. Exposed then completes the persistence story, and typed authentication protects the application's operations.

## Learning outcomes

Participants should be able to:

- Read and assemble a Ktor application, including startup, routing, and dependencies.
- Explain how JSON serialization relates to `ContentNegotiation` and plugin hooks.
- Distinguish plugin installation from execution, application scope from route scope, and shared configuration from per-call state.
- Locate a plugin's behavior by the hook it registers, not by the order it was installed in.
- Implement and test a small custom plugin that keeps per-call state.
- Select and configure common HTTP plugins according to the behavior their application needs.
- Connect routes to database operations using Exposed and explicit transaction boundaries.
- Return an expected failure as a sealed result and handle it exhaustively in the route.
- Decide, in application setup, which threads wait on the database.
- Use typed authentication to make authenticated identity available to handlers, and distinguish authentication from authorization.
- Verify the resulting behavior through HTTP requests and application tests.

## Format and timing

The two hours include demonstrations, a five-minute break, and questions. Participants are assumed to understand HTTP and backend development and to write Kotlin daily. Skip language basics; explain only the newer features the examples rely on, such as context parameters.

| Time | Topic |
| --- | --- |
| 00–10 | A running application, routing, and first test |
| 10–25 | JSON and `ContentNegotiation` |
| 25–45 | Plugin mechanics through HTTP examples |
| 45–55 | Build and test a small custom plugin |
| 55–60 | Break |
| 60–75 | Exposed: persist the API's data |
| 75–95 | Typed authentication and authorization |
| 95–110 | Complete the HTTP behavior: caching and conditional requests |
| 110–120 | Application walkthrough, lifecycle recap, and questions |

Testing appears throughout. The closing walkthrough connects the pieces rather than introducing testing for the first time.

## Running example

Use a small product catalogue API throughout the session.

| Endpoint | Teaching purpose |
| --- | --- |
| `GET /products/{id}` | Parameters, JSON, missing resources, persistence, and conditional GET |
| `POST /products` | Deserialization, validation, persistence, and authenticated admin access |
| `PUT /products/{id}` | Authenticated updates, a version precondition, and changed resource validators |
| `GET /me` | Typed principal and a response that must not be stored |
| `GET /public/info` | Route-scoped custom plugin and a per-request response header |

`Product` carries a `version` from the first slide, in the in-memory repository too. The conditional requests in section 7 depend on it.

Start with an in-memory repository. Replace it with an Exposed implementation while retaining the routes and service interface. Keep requests in a prepared IntelliJ `.http` file so each configuration change has an observable HTTP result.

## 1. A running application, routing, and first test — 10 minutes

Show the complete path from process startup to a response:

- Gradle dependencies and the selected server engine.
- `main`, `embeddedServer`, and an application module.
- `routing`, `get`, path parameters, and `call.respond`.
- A service supplied as a normal function parameter.
- One `testApplication` test using the same module.

The audience knows extension functions and lambdas with receivers. Show receiver types where they make the DSL readable, without explaining the language feature.

Use a short responsibility mapping for orientation:

| Familiar responsibility | Location in the example |
| --- | --- |
| Application startup | `main`, engine configuration, application module |
| Endpoint mapping | Routing DSL |
| Message conversion | `ContentNegotiation` and a serializer |
| Exception-to-response mapping | `StatusPages` |
| Request-wide behavior | Plugins and their hooks |
| Dependency construction | Application setup |

These are mappings of responsibilities, not claims of exact framework equivalence.

## 2. JSON and `ContentNegotiation` — 15 minutes

Use JSON to motivate the plugin abstraction:

1. Return JSON by explicitly serializing a DTO and calling `respondText` with the appropriate content type.
2. Show a second route repeating that work.
3. Move serialization into a deliberately limited custom response transformation.
4. Let the handler pass an object to `respond`.
5. Identify the responsibilities still missing: multiple types, request bodies, content types, `Accept`, and unsupported representations.
6. Install `ContentNegotiation { json() }` and identify what it takes over.

Restrict the naïve plugin to one known DTO and outgoing JSON. Its purpose is to expose the mechanism, not to reproduce the built-in plugin or introduce serializer discovery.

Establish three separate components:

- **kotlinx.serialization:** converts Kotlin values and JSON.
- **ContentNegotiation:** connects converters to HTTP receive/respond processing.
- **Ktor's plugin machinery:** provides the extension points where processing happens.

Then receive a request DTO. Briefly show required fields, nullable fields, and defaults. Distinguish compile-time types from runtime validation: a `String` does not establish that a product name is nonblank.

## 3. Plugin mechanics through HTTP examples — 20 minutes

Trace one request through the application, adding behavior as each mechanism is introduced.

| Mechanism | Example | Demonstration |
| --- | --- | --- |
| Installation and configuration | `ContentNegotiation` | Configuration registers behavior; handlers execute later |
| Receive transformation | JSON deserialization | Bytes become a DTO when the handler receives it |
| Validation after conversion | `RequestValidation` | Successfully decoded input can still be invalid |
| Failure handling | `StatusPages` | A validation exception becomes the chosen HTTP response |
| Response transformation | JSON serialization, then `Compression` | A Kotlin object and an encoded response body are different stages |
| Response headers | `DefaultHeaders` | Cross-cutting behavior leaves route code unchanged |
| Answering without a handler | `CORS` on a route subtree | The preflight `OPTIONS` is answered inside the subtree; outside it the same request is `405` |
| Per-call state and observation | `CallId` and `CallLogging` | Request identity connects processing and diagnostics |

Use a pipeline visual to show the relevant stage as each example is introduced. Treat a simple request-to-response diagram as a conceptual trace, then locate the actual hooks within it.

Make the trace real with a ten-line plugin that prints the body type at `onCall`, `onCallReceive`, `onCallRespond`, `on(ResponseBodyReadyForSend)`, `on(CallFailed)`, and `on(ResponseSent)`. Install it twice, before and after the other plugins, and send one request. The output shows:

- The first instance sees request bytes and a `Product`; the last sees a `NewProduct` and `TextContent`. Installation order decides the order within one hook.
- Both instances see the already compressed body at `ResponseBodyReadyForSend`, including the one installed before `Compression`. The hook's position decides the order across hooks.
- A failure that `StatusPages` handles reaches `CallFailed` only in plugins installed after it. An unhandled one reaches both.

Explain:

- Declaration, installation, and per-request execution.
- `onCall`, `onCallReceive`, and `onCallRespond`.
- `on(Hook)` as an equal part of the model. Of the plugins above only `ContentNegotiation` and `DefaultHeaders` use the three handlers: `RequestValidation` registers `on(RequestBodyTransformed)`, `StatusPages` `on(CallFailed)` and `on(ResponseBodyReadyForSend)`, and `Compression` a hook on the send pipeline's content-encoding phase.
- Transforming a body versus observing a call.
- Failure and response-completion hooks.
- Hook placement and execution order; installation order alone is not a sufficient model.
- Application scope versus route scope. `StatusPages` and `CallLogging` install on the application only; `ContentNegotiation`, `RequestValidation`, `Compression`, `DefaultHeaders`, `CallId`, and `CORS` also install on a route.
- Shared configuration versus per-call state.
- Failures while receiving input or preparing a response.

Demonstrate valid JSON, malformed JSON, invalid business input, and a missing resource. Inspect actual response headers for the header and compression examples.

For CORS, send a prepared preflight from an allowed origin, the same preflight outside the subtree, and a plain `GET` without an `Origin` header. The last one succeeds, which shows that CORS is a browser access policy, not authentication. Import `io.ktor.server.plugins.cors.routing.CORS`; the older application-level declaration is deprecated as an error. Move this row to the appendix if these teams do not own CORS themselves.

If pacing allows, open a small built-in plugin for a prepared two-minute source walkthrough of its configuration and hook registration.

## 4. Build and test a small custom plugin — 10 minutes

Consolidate the mechanics with a configurable, route-scoped `Server-Timing` plugin that reports how long each request took:

1. Start with the timing measured and the header written directly in a handler.
2. Extract the behavior with `createRouteScopedPlugin`.
3. Declare a configuration class containing the metric name.
4. Store a start mark in `call.attributes` from `onCall`.
5. Read it in `onCallRespond` and append the header.
6. Install the plugin under `/public`.
7. Test that a fast and a slow route under `/public` report different durations and a route outside the subtree has no header.

Identify which state is shared and which belongs to each request: the metric name is read once at installation, the start mark is created per call. Explain how `createApplicationPlugin` differs in installation scope, and when an ordinary function is sufficient instead of a plugin.

The earlier JSON transformation intentionally leaves responsibilities unimplemented and uses a single hook; this example adds configuration, per-call state, and scope, and is small enough to implement completely. A static header would not do: it has no per-call state, and `DefaultHeaders` installed in a route already provides it.

## 5. Exposed: persist the API's data — 15 minutes

Replace the in-memory repository with an Exposed implementation. Frame this around the question: **Where are the query, transaction, and database constraints expressed?**

| Duration | Content | Demonstration |
| --- | --- | --- |
| 3 minutes | Database setup and table definition | Connect a prepared datasource; define `Products` with a primary key, a unique name, and a `version` column |
| 4 minutes | Queries with the SQL DSL | Implement lookup and insertion; show the corresponding SQL |
| 4 minutes | Transactions and execution | Make the transaction boundary visible; show which thread a JDBC transaction runs on and what waits behind it |
| 2 minutes | Connect it to Ktor | Supply the database-backed repository and run the existing HTTP requests |
| 2 minutes | Tests and production boundaries | Show a prepared database integration test; identify where migrations and pooling belong |

Use the SQL DSL as the main path. Briefly locate the DAO API without teaching both approaches in detail. Do not present Exposed as a feature-for-feature replacement for Spring Data/JPA.

Use the JDBC driver with a connection pool. Present the blocking question as a policy chosen once in application setup, not as a judgement per query:

- A plain `transaction { }` in a handler runs on a Netty call-group thread, and that group is sized to the core count. Spring MVC with JPA blocks its request thread too, but Tomcat provides 200 of them by default.
- Demonstrate with two handler threads, two one-second queries in flight, and a request to `/health`: it waits about a second behind them, and answers in milliseconds once the transactions run on a dispatcher sized to the connection pool. Avoid throughput numbers.
- JDBC `suspendTransaction` allows suspending calls inside the transaction and still blocks the calling thread. Use it for the point that suspending is not the same as nonblocking.
- Say what the hop costs: every query pays a small penalty, the fast ones included, so that slow queries and an exhausted pool cannot stall unrelated requests. The golden path pays for the bad case.
- Pass the dispatcher to the repository as a constructor parameter, so the number of threads that may wait on the database is visible in setup.
- Show the same repository on the R2DBC driver in one slide: the table and the DSL are unchanged, the imports and the database type differ. Name the wider trade-offs without demonstrating them.

Address the audience's familiar persistence questions through the example:

- Where does a query execute?
- What defines the transaction boundary?
- How do generated IDs and nullable columns become Kotlin values?
- Where are uniqueness and other database constraints enforced?
- What happens when a database operation fails?
- How are schema changes deployed?

Model one known constraint failure as a value. `create` returns a sealed `CreateProduct` with `Created` and `NameTaken`, and the route maps it to `201` or `409` in an exhaustive `when`:

- The repository wraps the whole transaction in `try`/`catch`, so the rollback has happened before the exception becomes a value.
- It matches `ExposedSQLException` on SQL state `23505`, which is the same on PostgreSQL and H2, and rethrows everything else.
- With more than one unique constraint the SQL state does not say which one failed; mention it, do not solve it.

Contrast this with the earlier error handling: expected outcomes are return types the compiler makes the route handle, and `StatusPages` keeps the unexpected failures. Do not map arbitrary database failures to client errors.

Use the database connection pool as the main resource-lifecycle example. Prepare the database infrastructure in advance so setup does not consume the segment.

## 6. Typed authentication and authorization — 20 minutes

Protect an application that now performs meaningful persistent operations:

- Public callers can read products.
- Authenticated users can access `/me`.
- Administrators can create and update products.

Begin with a prepared bearer-token validator returning an application-owned `User`:

1. Credentials arrive.
2. A scheme validates them and returns `User?`.
3. `authenticateWith(scheme)` protects a route group.
4. The handler reads a non-null, typed `call.principal`.
5. `authenticateWithOptional(scheme)` exposes `principalOrNull`.
6. Role requirements distinguish authenticated access from permission to act.

| Request | Expected result |
| --- | --- |
| Protected route without credentials | `401` |
| Invalid credentials | `401` |
| Valid credentials | Handler receives `User` |
| Valid user without the required role | `403` |
| Valid administrator | Write succeeds |

Show that missing credentials and invalid credentials differ for optional authentication. Include a deliberate compile failure when accessing the typed principal outside the required authentication context. Explain the context parameter sufficiently to make the guarantee understandable.

Finish with a prepared JWT scheme showing how validation changes while the protected handler stays the same. Keep token verification and authorization clearly identified as runtime responsibilities.

This segment reinforces plugin mechanics: behavior attaches to a route group, can stop a request before the handler, and establishes context for the handler.

Pin the example's Ktor and Kotlin versions and verify API status and opt-ins before authoring. The existing fundamentals material labels typed authentication experimental in Ktor 3.6.0; make the status of the selected version explicit. The typed API is the same in 3.6.0 and 3.6.1. The role overloads of `authenticateWith` are being reworked on Ktor's development branch, so say on the slide that the role API may still change.

## 7. Caching and conditional requests — 15 minutes

Use persistence and authentication to make HTTP caching concrete:

1. Read a public product with a resource version.
2. Return a validator and an explicit cache policy.
3. Repeat the request conditionally and observe `304 Not Modified`.
4. Update the product through an authenticated endpoint.
5. Request it again and observe the changed representation.
6. Send the update with `If-Match` and observe where the precondition has to be checked.
7. Contrast this with `/me`, whose response uses `no-store`.

Connect `CachingHeaders` and `ConditionalHeaders` to the response-processing mechanisms already introduced: both register `on(ResponseBodyReadyForSend)`, after the handler and after serialization. Distinguish HTTP caching policy and conditional requests from server-side caching of database query results.

Explain how the application provides a meaningful validator for dynamic data:

- The handler sets the `ETag` from the row's `version` before responding, and `ConditionalHeaders` reads it from the response headers.
- The plugin's `version { call, content -> }` block receives the serialized `OutgoingContent`, not the `Product`, so it cannot derive a version from the entity.
- The `304` is decided after the handler and the query have run. It saves the response body, not the database round trip. Show the query count.

Do not imply that installing a plugin automatically determines the version of every database-backed response.

Use `If-Match` to show what the plugin does not do for writes:

- A handler that writes and then sets the new `ETag` answers `412` to a request carrying the correct current version, after the write has committed. The plugin compares at response time, against the new validator.
- Move the precondition into the write: `UPDATE … WHERE version = ?`, returning a sealed `UpdateProduct` with `Updated` and `VersionMismatch`. This is the second use of the pattern from section 5.
- Name it as the HTTP form of the optimistic locking the audience knows from `@Version`.

For `/me`, set `call.caching` in the handler or install `CachingHeaders` on the route.

Briefly locate other operational concerns in the prepared application or appendix: `HSTS`, forwarded headers, metrics, and rate limiting. Avoid turning this segment into a plugin catalogue.

Do not describe all these behaviors as Spring Boot defaults. Some belong to Spring Security and others require configuration. Use precise responsibility comparisons when helpful.

## 8. Application walkthrough, lifecycle recap, and questions — 10 minutes

Reserve approximately five minutes for the walkthrough and five for questions.

Trace a complete operation: authenticate a write, validate it, persist it within a transaction, retrieve it, and verify the HTTP response.

Run or highlight prepared tests covering:

- Valid and invalid JSON.
- Validation and missing-resource responses.
- Missing or invalid credentials and insufficient roles.
- Custom plugin scope and per-request durations.
- Database persistence and a known constraint failure returned as `NameTaken`.
- Conditional requests, a stale `If-Match`, and personalized cache policy.

Recap resource ownership using the database pool: where it is constructed, supplied, and closed. Reinforce that suspending functions do not automatically make blocking database work nonblocking, and that the choice of which threads wait on the database was made once, in setup. Distinguish in-process application tests from tests of a real database, server engine, or deployment.

## Existing content to reuse

- [Ktor Fundamentals](../ktor-fundamentals/slides.md): primary source for startup, routing, serialization, validation, testing, and typed authentication.
- [Status pages, testing, and metrics](../ktor-fundamentals/lessons/lesson-8.md): reuse validation, error handling, route scope, testing, and observability examples; expand the custom-plugin sketch into a complete example.
- [Authentication and authorization](../ktor-fundamentals/lessons/lesson-9.md): select scheme values, typed principals, optional authentication, JWT, and roles. Keep sessions and OIDC flows as reference material.
- [Full Stack Ktor plugin section](../ktor-full-stack-talk/lessons/lesson-4.md): reuse the pipeline visual and progressive installation pattern, extending it into concrete hooks and transformations.
- [Exposed Fundamentals](../exposed-fundamentals/slides.md): review for suitable table, query, and transaction examples during authoring.

Build a focused sequence rather than concatenating existing lessons.

## Preparation and scope

- Target approximately 35–45 substantive slides, using progressive code reveals, plus an appendix.
- Prepare runnable checkpoints so live coding is concentrated on the custom plugin and small changes.
- Compile all complete Kotlin examples against pinned versions; clearly mark deliberately partial examples.
- Prepare HTTP requests and deterministic tests for each demonstrated behavior.
- Prepare the database, schema, sample data, and authentication fixtures before the session.
- Verify hook ordering, route-scope behavior, and response transformations against the selected Ktor version. The behaviors described in sections 3, 4, 5, and 7 were observed on Ktor 3.6.0 and Exposed 1.5.0 with H2; repeat them on the session's database, where the cause of a constraint failure is a different driver class.
- Run the R2DBC repository against the session's database before showing it; so far it has only been compiled.
- The runs behind those observations are in [`demos`](demos): `./gradlew -q demo -Pmain=Demo4Kt` from that directory.

| Main class | Shows |
| --- | --- |
| `Demo1Kt` | Static header plugin next to `DefaultHeaders`; the `Server-Timing` plugin |
| `Demo3Kt` | Route-scoped `CORS`: preflight inside and outside the subtree |
| `Demo4Kt` | Hook trace for valid, invalid, and malformed JSON |
| `Demo5Kt` | `ETag` set in the handler, `304`, and `If-Match` on a write |
| `Demo6Kt` | The thread a JDBC transaction runs on; the exception a duplicate insert raises |
| `Demo7Kt` | Sealed `CreateProduct` result mapped to `201` and `409` |
| `Demo8Kt` | `/health` behind two slow queries: blocking, `suspendTransaction`, offloaded |
- Use factual titles and observable behavior rather than broad claims about “no magic.”
- Keep architecture prescriptions, DI preferences, and unrelated libraries outside the teaching objectives.

Appendix topics: Resources, sessions/OIDC login, OpenAPI, SSE/WebSockets, advanced pipeline phases, deployment packaging, detailed metrics, rate limiting, proxy configuration, and additional Exposed queries.

If time slips, shorten operational pointers, the optional source walkthrough, and the CORS row first. Preserve the JSON-to-plugin progression, the hook trace, the complete custom plugin, Exposed integration with the sealed result, typed authentication, and the conditional caching and `If-Match` demonstration.

## Reference documentation

- [Ktor custom server plugins](https://ktor.io/docs/server-custom-plugins.html)
- [Ktor server plugins](https://ktor.io/docs/server-plugins.html)
- [Ktor type-safe authentication](https://ktor.io/docs/server-typed-auth.html)
- [Ktor caching headers](https://ktor.io/docs/server-caching-headers.html)
- [Ktor conditional headers](https://ktor.io/docs/server-conditional-headers.html)
- [Ktor CORS](https://ktor.io/docs/server-cors.html)
- [Spring Boot application properties](https://docs.spring.io/spring-boot/appendix/application-properties/)
- [Spring Security response headers](https://docs.spring.io/spring-security/reference/servlet/exploits/headers.html)
