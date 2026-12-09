---
theme: kotlin
title: Ktor for Spring Boot developers
favicon: /ktor.svg
transition: fade
layout: cover
class: fundamentals-cover
canvasWidth: 1440
aspectRatio: 16/9
colorSchema: both
highlighter: shiki
duration: 120min
info: |
  Introduction to Ktor for backend developers. One catalogue API from `main` to a cached,
  authenticated, persisted response: plugins and their hooks, Exposed, typed
  authentication, and conditional requests.
themeConfig:
  kodee: greeting
  snippets:
    dir: src/main/kotlin/presentation/snippets
    package: presentation.snippets
    imports:
      - presentation.support.*
kodee: welcome
---

<!-- @formatter:off -->

# Ktor · Rabobank

## One request, from `main` to the response

Ktor 3.6.0 · Exposed 1.5.0 · Kotlin 2.4.20

<!--
Two hours, one small HTTP application. The question for every slide is the
same: which code runs when a request arrives. Spring is the reference point
for where a responsibility lives, not a contest.
-->

---
layout: intro
class: section-slide agenda-slide
kodee: wave
---

# Product Catalog

1. A running application and its first test
2. Content negotiation
3. Plugins and their hooks
4. A plugin of your own
5. Exposed: persist the catalogue
6. Authentication
7. Caching and conditional requests
8. One operation, end to end

<!--
0–10, 10–25, 25–45, 45–55, a five-minute break, then 60–75, 75–95, 95–110 and
the last ten minutes for the walkthrough and questions. Testing appears in
every part; the end connects the pieces.
-->

---
src: ./lessons/01-application.md
---
---
src: ./lessons/02-json.md
---
---
src: ./lessons/03-plugins.md
---

[//]: # (---)

[//]: # (src: ./lessons/04-custom-plugin.md)

[//]: # (---)
---
src: ./lessons/05-exposed.md
---
---
src: ./lessons/06-authentication.md
---
---
src: ./lessons/07-caching.md
---
---
src: ./lessons/08-walkthrough.md
---
---
src: ./lessons/closing.md
---
