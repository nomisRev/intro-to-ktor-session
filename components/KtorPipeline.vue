<script setup>
import { computed } from 'vue'

const props = defineProps({
  /** Name of the plugin drawn next to the handler on both rows; empty keeps the anonymous `Plugin` cards. */
  plugin: { type: String, default: '' },
  expandPlugin: { type: Boolean, default: false },
  incoming: { type: String, default: '' },
  outgoing: { type: String, default: '' },
})

/** Splits a camel-case plugin name into the words a card may wrap between. */
const pluginWords = computed(() => props.plugin.split(/(?=[A-Z])/))
</script>

<template>
  <div
    class="ktor-pipeline"
    :class="{ 'ktor-pipeline--expanded': expandPlugin }"
    role="img"
    :aria-label="plugin
      ? `A request enters Routing, passes through the installed plugins, the last of them ${plugin}, and reaches the handler; the response leaves the handler and passes back through ${plugin} and the other plugins, then Routing.`
      : 'A request enters Routing, passes through the installed plugins and reaches the handler; the response leaves the handler and passes back through the plugins, then Routing.'"
  >
    <!-- Request row: left to right -->
    <div class="pipeline-card pipeline-card--message">request</div>
    <div class="pipeline-arrow pipeline-arrow--right" aria-hidden="true"><i></i><svg viewBox="0 0 12 20"><path d="M2 2 L10 10 L2 18" /></svg></div>
    <div class="pipeline-card pipeline-card--plugin pipeline-card--routing">Routing</div>
    <div class="pipeline-arrow pipeline-arrow--right" aria-hidden="true"><i></i><svg viewBox="0 0 12 20"><path d="M2 2 L10 10 L2 18" /></svg></div>
    <div v-if="plugin" class="pipeline-card pipeline-card--plugin pipeline-card--named"><span><template v-for="(word, index) in pluginWords" :key="index"><wbr v-if="index > 0">{{ word }}</template></span><span v-if="incoming" class="pipeline-note pipeline-note--incoming"><span class="pipeline-note-direction">incoming →</span> {{ incoming }}</span></div>
    <div v-else class="pipeline-card pipeline-card--plugin">Plugin</div>
    <div v-if="!expandPlugin" class="pipeline-arrow pipeline-arrow--right" aria-hidden="true"><i></i><svg viewBox="0 0 12 20"><path d="M2 2 L10 10 L2 18" /></svg></div>
    <div v-if="!expandPlugin" class="pipeline-card pipeline-card--more">…</div>
    <div class="pipeline-arrow pipeline-arrow--right" aria-hidden="true"><i></i><svg viewBox="0 0 12 20"><path d="M2 2 L10 10 L2 18" /></svg></div>
    <div class="pipeline-card pipeline-card--handler">handler</div>

    <!-- Response row: right to left -->
    <div class="pipeline-card pipeline-card--message pipeline-card--response">response</div>
    <div class="pipeline-arrow pipeline-arrow--left" aria-hidden="true"><svg viewBox="0 0 12 20"><path d="M10 2 L2 10 L10 18" /></svg><i></i></div>
    <div class="pipeline-card pipeline-card--plugin pipeline-card--routing">Routing</div>
    <div class="pipeline-arrow pipeline-arrow--left" aria-hidden="true"><svg viewBox="0 0 12 20"><path d="M10 2 L2 10 L10 18" /></svg><i></i></div>
    <div v-if="plugin" class="pipeline-card pipeline-card--plugin pipeline-card--named"><span><template v-for="(word, index) in pluginWords" :key="index"><wbr v-if="index > 0">{{ word }}</template></span><span v-if="outgoing" class="pipeline-note pipeline-note--outgoing"><span class="pipeline-note-direction">outgoing ←</span> {{ outgoing }}</span></div>
    <div v-else class="pipeline-card pipeline-card--plugin">Plugin</div>
    <div v-if="!expandPlugin" class="pipeline-arrow pipeline-arrow--left" aria-hidden="true"><svg viewBox="0 0 12 20"><path d="M10 2 L2 10 L10 18" /></svg><i></i></div>
    <div v-if="!expandPlugin" class="pipeline-card pipeline-card--more">…</div>
    <div class="pipeline-arrow pipeline-arrow--left" aria-hidden="true"><svg viewBox="0 0 12 20"><path d="M10 2 L2 10 L10 18" /></svg><i></i></div>

  </div>
</template>

<style scoped>
.ktor-pipeline {
  --pipeline-ink: var(--fundamentals-ink, #1f2023);
  --pipeline-purple: var(--fundamentals-purple, #7954f6);
  --pipeline-pink: var(--fundamentals-pink, #eb55e6);
  --pipeline-surface: rgb(255 255 255 / 90%);
  --pipeline-arrow: 2.6rem;
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr) var(--pipeline-arrow)) minmax(0, 1fr);
  grid-template-rows: 5.2rem 3.4rem 5.2rem;
  width: min(100%, 74rem);
  margin: 2.4rem auto 1rem;
  isolation: isolate;
}

.ktor-pipeline--expanded .pipeline-card--named { grid-column: span 3; }

.pipeline-card {
  display: flex;
  box-sizing: border-box;
  align-items: center;
  justify-content: center;
  border: 1px solid rgb(121 84 246 / 42%);
  border-radius: 1rem;
  background: var(--pipeline-surface);
  box-shadow: 0 0.55rem 1.45rem rgb(31 32 35 / 9%);
  color: var(--pipeline-ink);
  font-size: 1.55rem;
  font-weight: 800;
  letter-spacing: -0.035em;
}

.pipeline-card--message {
  background: linear-gradient(110deg, rgb(121 84 246 / 13%), rgb(235 85 230 / 10%));
  font-family: var(--slidev-font-mono);
  font-size: 1.35rem;
  font-weight: 700;
  letter-spacing: -0.02em;
}
.pipeline-card--plugin { color: var(--pipeline-purple); }
.pipeline-card--routing {
  border-color: rgb(235 85 230 / 48%);
  background: linear-gradient(135deg, rgb(235 85 230 / 11%), var(--pipeline-surface));
  color: #b731ae;
}
.pipeline-card--named {
  border-color: var(--pipeline-purple);
  background: linear-gradient(135deg, rgb(121 84 246 / 14%), var(--pipeline-surface));
  font-family: var(--slidev-font-mono);
  font-size: 1.1rem;
  font-weight: 700;
  line-height: 1.15;
  letter-spacing: -0.02em;
  text-align: center;
}
.pipeline-card--more {
  border-style: dashed;
  box-shadow: none;
  color: var(--pipeline-pink);
  font-size: 2rem;
}
.pipeline-card--handler {
  border-color: var(--pipeline-purple);
  background: var(--pipeline-purple);
  color: #fff;
  font-family: var(--slidev-font-mono);
  font-size: 1.35rem;
  font-weight: 700;
  letter-spacing: -0.02em;
}

/* Arrows: a line that fills its cell, a chevron at the pointing end. */
.pipeline-arrow {
  display: flex;
  align-items: center;
  padding: 0 0.3rem;
  color: var(--pipeline-purple);
}
.pipeline-arrow i {
  display: block;
  flex: 1 1 0;
  height: 3px;
  border-radius: 2px;
  background: currentColor;
  opacity: 0.85;
}
.pipeline-arrow svg {
  flex: 0 0 auto;
  width: 0.7rem;
  height: 1.15rem;
  fill: none;
  stroke: currentColor;
  stroke-width: 2.6;
  stroke-linecap: round;
  stroke-linejoin: round;
  opacity: 0.85;
}
.pipeline-arrow--right svg { margin-left: -2px; }
.pipeline-arrow--left { color: var(--pipeline-pink); }
.pipeline-arrow--left svg { margin-right: -2px; }

/* Keep both paths aligned around one handler spanning their full height. */
.ktor-pipeline > * { grid-row: 1; }
.ktor-pipeline > .pipeline-card--response,
.ktor-pipeline > .pipeline-card--response ~ * { grid-row: 3; }
.pipeline-card--response { grid-column: 1; }
.ktor-pipeline > .pipeline-card--handler {
  grid-column: 9;
  grid-row: 1 / 4;
}

html.dark .ktor-pipeline { --pipeline-surface: rgb(35 34 42 / 92%); }
html.dark .pipeline-card { box-shadow: 0 0.55rem 1.45rem rgb(0 0 0 / 24%); }
html.dark .pipeline-card--named {
  border-color: var(--pipeline-purple);
  background: linear-gradient(135deg, rgb(121 84 246 / 14%), var(--pipeline-surface));
  font-family: var(--slidev-font-mono);
  font-size: 1.1rem;
  font-weight: 700;
  line-height: 1.15;
  letter-spacing: -0.02em;
  text-align: center;
}
.pipeline-card--more { box-shadow: none; }
html.dark .pipeline-card--routing { color: var(--pipeline-pink); }
/* Give the annotated flow more room while preserving the other diagrams. */
.ktor-pipeline--expanded {
  grid-template-rows: 6rem 5rem 6rem;
}
/* Wide named cards use the same typography as Routing. */
.ktor-pipeline--expanded .pipeline-card--named {
  position: relative;
  font-family: inherit;
  font-size: 1.55rem;
  font-weight: 800;
  letter-spacing: -0.035em;
}
.pipeline-note {
  position: absolute;
  left: 50%;
  transform: translateX(-50%);
  white-space: nowrap;
  font-family: var(--slidev-font-mono);
  font-size: 1.35rem;
  font-weight: 500;
  font-style: italic;
  letter-spacing: -0.02em;
}
.pipeline-note-direction { font-family: var(--slidev-font-sans); font-weight: 700; font-style: normal; margin-right: 0.35rem; }
.pipeline-note--incoming { bottom: calc(100% + 1.2rem); color: var(--pipeline-purple); }
.pipeline-note--outgoing { top: calc(100% + 1.2rem); color: var(--pipeline-pink); }
</style>
