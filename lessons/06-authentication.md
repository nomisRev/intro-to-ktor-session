---
layout: intro
class: section-slide
kodee: wave
---

<!-- @formatter:off -->

<div class="lesson-number">Part 6</div>

# Authentication

## A principal the compiler knows about

---

# A scheme is a value with a principal type

> Experimental in Ktor 3.6.0

<DrawnAnnotation text="bearer<User>" label="The application's own `User`, not a library principal" :geometry="{ label: { x: 0.4786, y: 0.4812, width: 0.4736 } }" />
<DrawnAnnotation text="Tokens.find(credential.token)" label="`null` rejects the request: the handler never runs" :geometry="{ label: { x: 0.7198, y: 0.229, width: 0.4632 } }" />

```kotlin
import io.ktor.server.auth.bearer

val bearerAuth = bearer<User>("catalogue") {
  validate { credential -> Tokens.find(credential.token) }
}
```

<!--
The token validator is prepared: a table from token to `User`. Nothing is
installed and no name is looked up later; the scheme is a value that the
routes refer to. The typed API needs
`-opt-in=io.ktor.utils.io.ExperimentalKtorApi`; the `authenticate("name")`
API it sits beside is stable and remains.
-->

---

# Inside `authenticateWith`, the principal exists

<DrawnAnnotation text="authenticateWith(bearerAuth)" label="No valid token, no handler: `401`" :geometry="{ label: { x: 0.7035, y: 0.3078, width: 0.3021 } }" />
<DrawnAnnotation text="call.principal" label="A `User`, not a `User?`: no cast, no null check" :geometry="{ label: { x: 0.6836, y: 0.4025, width: 0.4153 } }" />

```kotlin
import io.ktor.server.auth.authenticateWith
import io.ktor.server.auth.principal
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get

fun Route.me() {
  authenticateWith(bearerAuth) { // [!context PrincipalContext<User>]
    get("/me") {
      call.respond(Me(call.principal.name))
    }
  }
}
```
```console
GET /me  ->  401 Unauthorized
  WWW-Authenticate: Bearer
GET /me  ->  200 OK
  {"name":"Linus"}
```

<!--
In Spring Security the principal is an `Object` on the
`SecurityContext`, or an `@AuthenticationPrincipal` parameter resolved
at runtime. Here the block puts a `PrincipalContext<User>` in scope and
`call.principal` reads its type from it.
-->

---

# Outside the block, it does not compile

<DrawnAnnotation text="get(&quot;/public/me&quot;)" label="A route nobody protected" color="red" :geometry="{ label: { x: 0.4095, y: 0.3748, width: 0.2521 } }" />

```kotlin
import io.ktor.server.auth.principal
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get

fun Route.me() {
  get("/public/me") {
    call.respond(Me(call.principal.name)) // [!error call.principal No context argument for 'authCtx: PrincipalContext<P>' found.]
  }
}
```

<!--
The mistake that costs a `NullPointerException` in production elsewhere:
a handler that assumes a user on a route that has none. Here it is a red
line before the application starts.
-->

---

# `principal` asks for a context parameter

<DrawnAnnotation text="context(authCtx: PrincipalContext<P>)" label="Required at the call site, supplied by the enclosing block" :geometry="{ label: { x: 0.7156, y: 0.2735, width: 0.3486 } }" />
<DrawnAnnotation text="context(PrincipalContext<P>) Route.() -> Unit" label="`authenticateWith` is where it comes from" color="var(--fundamentals-blue)" :geometry="{ label: { x: 0.7486, y: 0.3743, width: 0.4056 } }" />

```kotlin no-compile
context(authCtx: PrincipalContext<P>)
val <P : Any> ApplicationCall.principal: P

fun <P : Any> Route.authenticateWith(
  scheme: AuthenticationScheme<P>,
  build: context(PrincipalContext<P>) Route.() -> Unit,
): Route
```

<!--
Signatures simplified from `ktor-server-auth`. A context parameter is an
argument the compiler passes for you when one is in scope, and refuses to
invent when none is. That is the whole mechanism: no reflection, no
thread-local.
-->

---

# Optional means missing, not invalid

<DrawnAnnotation text="authenticateWithOptional(bearerAuth)" />
<DrawnAnnotation text="call.principalOrNull" label="A `User?`: the type says a guest is possible" :geometry="{ label: { x: 0.7503, y: 0.4025, width: 0.4021 } }" />
<DrawnAnnotation text="200 OK" :line="1" label="No token" :geometry="{ label: { x: 0.5105, y: 0.6175, width: 0.0951 } }" />
<DrawnAnnotation text="401 Unauthorized" label="A token that is wrong is still rejected" color="red" :geometry="{ label: { x: 0.6414, y: 0.6852, width: 0.3549 } }" />

```kotlin
import io.ktor.server.auth.authenticateWithOptional
import io.ktor.server.auth.principalOrNull
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get

fun Route.greeting() {
  authenticateWithOptional(bearerAuth) { // [!context OptionalPrincipalContext<User>]
    get("/greeting") {
      call.respondText("Hello, ${call.principalOrNull?.name ?: "guest"}")
    }
  }
}
```
```console
GET /greeting  ->  200 OK
  Hello, guest
GET /greeting  ->  401 Unauthorized
GET /greeting  ->  200 OK
  Hello, Linus
```

<!--
Run of `Demo10Kt`: no token, a wrong token, Linus's token. A client that
sends credentials gets them checked; only the absence of credentials is
optional.
-->

---

# Roles are derived from the principal

> Experimental: the role API may still change

<DrawnAnnotation text="enum class Role : AuthenticationRole" label="The application's roles, as a type" :geometry="{ label: { x: 0.2071, y: 0.5781, width: 0.3132 } }" />
<DrawnAnnotation text="withRoles { user -> user.roles }" label="A second scheme value, built from the first" :geometry="{ label: { x: 0.7458, y: 0.5732, width: 0.4111 } }" />

```kotlin
import io.ktor.server.auth.AuthenticationRole
import io.ktor.server.auth.withRoles

enum class Role : AuthenticationRole { Reader, Admin }

data class User(val name: String, val roles: Set<Role>)

val roleAuth = bearerAuth.withRoles { user -> user.roles }
```

<!--
Authentication answered who; this answers what they may do, from data
the application already has on its own `User`. No string role names, no
`hasRole('ADMIN')` expression.
-->

---

# A missing role is `403`, a missing user is `401`

<DrawnAnnotation text="roles = setOf(Role.Admin)" label="The requirement sits on the route, next to what it protects" :geometry="{ label: { x: 0.674, y: 0.4041, width: 0.5549 } }" />
<DrawnAnnotation text="401 Unauthorized" label="No token" :geometry="{ label: { x: 0.5217, y: 0.6177, width: 0.0951 } }" />
<DrawnAnnotation text="403 Forbidden" label="Linus: authenticated, a `Reader`" color="red" :geometry="{ label: { x: 0.5915, y: 0.6765, width: 0.3 } }" />
<DrawnAnnotation text="201 Created" label="Ada: an `Admin`" :geometry="{ label: { x: 0.3471, y: 0.7943, width: 0.1458 } }" />

```kotlin
import io.ktor.http.HttpStatusCode.Companion.Created
import io.ktor.server.auth.authenticateWith
import io.ktor.server.auth.principal
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.post

fun Route.adminRoutes() {
  authenticateWith(roleAuth, roles = setOf(Role.Admin)) {
    post("/products") {
      call.respondText("created by ${call.principal.name}", status = Created)
    }
  }
}
```
```console
POST /products  ->  401 Unauthorized
POST /products  ->  403 Forbidden
POST /products  ->  201 Created
  created by Ada
```

<!--
Run of `Demo10Kt`. The same three requests are in the `.http` file. The
handler still reads a non-null `User`; the role check happened before it.
-->

---
class: table-slide
---

# Four outcomes, three status codes

| Request | Result |
| --- | --- |
| No credentials | `401 Unauthorized` |
| Invalid credentials | `401 Unauthorized` |
| Authenticated, role missing | `403 Forbidden` |
| Authenticated, role present | The handler runs |

<!--
The table to test against. Each row is one request in the prepared file,
and one assertion in the route tests.
-->

---

# A JWT changes the scheme, not the handlers

<DrawnAnnotation text="jwt<User>" label="The same principal type" :geometry="{ label: { x: 0.446, y: 0.549, width: 0.2326 } }" />
<DrawnAnnotation text="verifier(" label="Signature and issuer: checked before `validate` sees a claim" :geometry="{ label: { x: 0.483, y: 0.6059, width: 0.5729 } }" />
<DrawnAnnotation text="User(name, roles.map(Role::valueOf).toSet())" label="Claims become the application's `User`" :geometry="{ label: { x: 0.7674, y: 0.5448, width: 0.3681 } }" />

```kotlin
import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.server.auth.jwt.jwt
import io.ktor.server.auth.withRoles

val jwtAuth = jwt<User>("catalogue-jwt") {
  verifier(JWT.require(Algorithm.HMAC256(secret)).withIssuer(issuer).build())
  validate { credential ->
    val name = credential.payload.getClaim("name").asString()
    val roles = credential.payload.getClaim("roles")
      .asList(String::class.java).orEmpty()
    if (name == null) null else User(name, roles.map(Role::valueOf).toSet())
  }
}

val roleAuth = jwtAuth.withRoles { user -> user.roles }
```

<!--
Shown, not live-coded. With `roleAuth` built from this scheme, the
protected routes compile unchanged and the same three requests give
`401`, `403`, `201`: a forged signature is a `401`. An identity provider
replaces the shared secret with a JWK set; the handlers still see a
`User`.
-->

---

# The principal is a type, the token is still data

- `bearer<User>`, `jwt<User>` → a scheme is a value
- `authenticateWith(scheme) { }` → `call.principal` is a `User`
- `authenticateWithOptional` → `call.principalOrNull`, a `User?`
- `withRoles` and `roles = setOf(…)` → `403` before the handler

> **The compiler checks that a principal exists.**
>
> Tokens and roles are still checked on every request, at runtime.
