---
layout: intro
class: section-slide
kodee: wave
---

<!-- @formatter:off -->

<div class="lesson-number">Part 5</div>

# Authentication

## A principal the compiler knows about

---

# A scheme is a value with a principal type

> Experimental in Ktor 3.6.0

<DrawnAnnotation on="0" text="bearer<User>" label="The application's own `User`, not a library principal" :geometry="{ label: { x: 0.6103, y: 0.2197, width: 0.4046 }, connector: { type: 'quadratic', start: { x: 0.3743, y: 0.3221 }, control: { x: 0.3722, y: 0.2395 }, end: { x: 0.4942, y: 0.2054 } } }" />
<DrawnAnnotation on="1" text="Tokens.find(credential.token)" label="`null` rejects the request: the handler never runs" :geometry="{ label: { x: 0.6391, y: 0.4901, width: 0.5305 }, connector: { type: 'quadratic', start: { x: 0.2894, y: 0.4362 }, control: { x: 0.2973, y: 0.5088 }, end: { x: 0.3934, y: 0.4967 } } }" />

```kotlin
import io.ktor.server.auth.bearer

val bearerAuth = bearer<User>("catalogue") { // [!this TypedBearerAuthConfig<User>]
  validate { credential -> // [!this RoutingContext]
    Tokens.find(credential.token)
  }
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

<DrawnAnnotation text="authenticateWith(bearerAuth)" label="No valid token: `401`" :geometry="{ label: { x: 0.7111, y: 0.3058, width: 0.3021 }, connector: { type: 'quadratic', start: { x: 0.3937, y: 0.2701 }, control: { x: 0.5012, y: 0.3297 }, end: { x: 0.6118, y: 0.3056 } } }" />
<DrawnAnnotation text="call.principal" label="A `User`, not a `User?`: no cast, no null check" :geometry="{ label: { x: 0.6836, y: 0.4025, width: 0.4153 }, connector: { type: 'quadratic', start: { x: 0.4380, y: 0.3684 }, control: { x: 0.4459, y: 0.3811 }, end: { x: 0.4708, y: 0.4023 } } }" />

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

<DrawnAnnotation text="get(&quot;/public/me&quot;)" label="A route nobody protected" color="red" :geometry="{ label: { x: 0.4936, y: 0.2211, width: 0.2521 }, connector: { type: 'quadratic', start: { x: 0.2708, y: 0.2684 }, control: { x: 0.3302, y: 0.2676 }, end: { x: 0.3706, y: 0.2393 } } }" />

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

<DrawnAnnotation text="context(authCtx: PrincipalContext<P>)" label="Required at the call site, supplied by the enclosing block" :geometry="{ label: { x: 0.7089, y: 0.2371, width: 0.3486 }, connector: { type: 'quadratic', start: { x: 0.4726, y: 0.2191 }, control: { x: 0.5280, y: 0.1948 }, end: { x: 0.5820, y: 0.2228 } } }" />
<DrawnAnnotation text="context(PrincipalContext<P>) Route.() -> Unit" label="`authenticateWith` is where it comes from" color="var(--fundamentals-blue)" :geometry="{ label: { x: 0.6917, y: 0.5611, width: 0.4056 } }" />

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
<DrawnAnnotation text="call.principalOrNull" label="A `User?`: the type says a guest is possible" :geometry="{ label: { x: 0.6538, y: 0.4528, width: 0.4021 } }" />
<DrawnAnnotation text="200 OK" :line="1" label="No token" :geometry="{ label: { x: 0.5179, y: 0.6094, width: 0.0951 }, connector: { type: 'quadratic', start: { x: 0.3372, y: 0.5922 }, control: { x: 0.4011, y: 0.6310 }, end: { x: 0.4676, y: 0.6099 } } }" />
<DrawnAnnotation text="401 Unauthorized" label="A token that is wrong is still rejected" color="red" :geometry="{ label: { x: 0.6380, y: 0.6949, width: 0.3549 }, connector: { type: 'quadratic', start: { x: 0.4363, y: 0.6993 }, control: { x: 0.4457, y: 0.7036 }, end: { x: 0.4552, y: 0.6993 } } }" />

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

<DrawnAnnotation text="enum class Role : AuthenticationRole" label="The application's roles, as a type" :geometry="{ label: { x: 0.7868, y: 0.3589, width: 0.3223 }, connector: { type: 'quadratic', start: { x: 0.4530, y: 0.3438 }, control: { x: 0.5367, y: 0.3859 }, end: { x: 0.6217, y: 0.3527 } } }" />
<DrawnAnnotation text="withRoles { user -> user.roles }" label="A second scheme value, built from the first" :geometry="{ label: { x: 0.5563, y: 0.6709, width: 0.4625 }, connector: { type: 'quadratic', start: { x: 0.4506, y: 0.5753 }, control: { x: 0.4515, y: 0.6023 }, end: { x: 0.4464, y: 0.6467 } } }" />

```kotlin
import io.ktor.server.auth.AuthenticationRole
import io.ktor.server.auth.withRoles

enum class Role : AuthenticationRole { Reader, Admin }

data class User(val name: String, val roles: Set<Role>)

val roleAuth =
  bearerAuth.withRoles { user -> user.roles }
```

<!--
Authentication answered who; this answers what they may do, from data
the application already has on its own `User`. No string role names, no
`hasRole('ADMIN')` expression.
-->

---

# A missing role is `403`, a missing user is `401`

<DrawnAnnotation text="roles = setOf(Role.Admin)" label="The requirement sits on the route, next to what it protects" :geometry="{ label: { x: 0.6740, y: 0.4041, width: 0.5549 }, connector: { type: 'quadratic', start: { x: 0.4373, y: 0.2769 }, control: { x: 0.4387, y: 0.3265 }, end: { x: 0.4373, y: 0.3846 } } }" />
<DrawnAnnotation text="401 Unauthorized" label="No token" :geometry="{ label: { x: 0.5453, y: 0.5865, width: 0.0951 }, connector: { type: 'quadratic', start: { x: 0.4603, y: 0.5850 }, control: { x: 0.4782, y: 0.5936 }, end: { x: 0.4962, y: 0.5864 } } }" />
<DrawnAnnotation text="403 Forbidden" label="Linus: authenticated, a `Reader`" color="red" :geometry="{ label: { x: 0.6114, y: 0.6436, width: 0.3000 }, connector: { type: 'quadratic', start: { x: 0.4267, y: 0.6312 }, control: { x: 0.4404, y: 0.6417 }, end: { x: 0.4557, y: 0.6431 } } }" />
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

<DrawnAnnotation text="jwt<User>" label="The same principal type" :geometry="{ label: { x: 0.7524, y: 0.1935, width: 0.2326 }, connector: { type: 'quadratic', start: { x: 0.3153, y: 0.2247 }, control: { x: 0.4758, y: 0.2373 }, end: { x: 0.6367, y: 0.2002 } } }" />

```kotlin{1,9}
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

---

# A JWT changes the scheme, not the handlers

<DrawnAnnotation text="verifier(" label="Signature and issuer: checked before `validate` sees a claim" :geometry="{ label: { x: 0.4108, y: 0.5832, width: 0.6763 }, connector: { type: 'quadratic', start: { x: 0.0687, y: 0.2807 }, control: { x: 0.0635, y: 0.4079 }, end: { x: 0.1091, y: 0.5557 } } }" />

```kotlin{2}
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

---

# A JWT changes the scheme, not the handlers

<DrawnAnnotation text="User(name, roles.map(Role::valueOf).toSet())" label="Claims become the application's `User`" :geometry="{ label: { x: 0.6972, y: 0.5772, width: 0.3681 } }" />

```kotlin{3-8}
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
HMAC with a shared secret keeps the fixture small. Against a real identity
provider the verifier is built from its JWKS endpoint and the algorithm is
RS256 or ES256; the handlers still do not change. A `roles` claim that is
not a `Role` makes `valueOf` throw, which surfaces as a `500`: drop or map
unknown roles in real code.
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

---
class: table-slide
---

# Other ways to authenticate

| When you have… | Ktor provides… |
| --- | --- |
| A username and password | Basic, Digest, form authentication; LDAP validation |
| A key sent by an API client | API key authentication |
| A user returning in a browser | Sessions, including typed sessions |
| An external login provider | OAuth 2.0; OIDC adds identity |
| An enterprise SAML provider | SAML support coming in **3.7.0** |
| Your own credential format | Custom authentication providers |

<!--
Bearer and JWT are the examples, not the whole authentication API.
Basic needs HTTPS; Base64 does not protect a password.
The SAML version is the session author's roadmap note.

Other typed building blocks: authenticateWithAnyOf accepts alternative
schemes; orAnonymous supplies a guest principal only when credentials are
absent; mapPrincipal turns a verified principal into the application's type.
Named providers and typed schemes can coexist. Custom authorization can
use AuthenticationChecked when role checks are not enough.
Sources:
https://ktor.io/docs/server-auth.html
https://ktor.io/docs/server-typed-auth.html
-->