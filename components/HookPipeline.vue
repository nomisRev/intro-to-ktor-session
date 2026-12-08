<script setup>
/**
 * The hooks one call passes, in the order they run. The request row reads
 * left to right, the response row right to left under it, and `CallFailed`
 * sits below both because any stage can end there.
 */
const requestHooks = [
  { name: 'onCall', note: 'before routing picks a handler' },
  { name: 'onCallReceive', note: 'bytes become a body' },
]
const responseHooks = [
  { name: 'onCallRespond', note: 'a value becomes content' },
  { name: 'ResponseBodyReadyForSend', note: 'encoded, headers set' },
  { name: 'ResponseSent', note: 'observe only' },
]
</script>

<template>
  <div
    class="hook-pipeline"
    role="img"
    aria-label="A call passes onCall and onCallReceive before the handler, then onCallRespond, ResponseBodyReadyForSend and ResponseSent after it. A failure at any stage goes to CallFailed."
  >
    <div class="hook-row">
      <span class="hook-end">request</span>
      <template v-for="hook in requestHooks" :key="hook.name">
        <span class="hook-arrow" aria-hidden="true">→</span>
        <span class="hook-card"><code>{{ hook.name }}</code><small>{{ hook.note }}</small></span>
      </template>
      <span class="hook-arrow" aria-hidden="true">→</span>
      <span class="hook-card hook-card--handler"><code>handler</code><small>your code</small></span>
    </div>
    <div class="hook-row hook-row--response">
      <span class="hook-end">response</span>
      <template v-for="hook in [...responseHooks].reverse()" :key="hook.name">
        <span class="hook-arrow" aria-hidden="true">←</span>
        <span class="hook-card hook-card--response"><code>{{ hook.name }}</code><small>{{ hook.note }}</small></span>
      </template>
    </div>
    <div class="hook-row hook-row--failed">
      <span class="hook-card hook-card--failed"><code>CallFailed</code><small>an exception from any stage</small></span>
    </div>
  </div>
</template>

<style scoped>
.hook-pipeline {
  --hook-ink: var(--fundamentals-ink, #1f2023);
  --hook-purple: var(--fundamentals-purple, #7954f6);
  --hook-pink: var(--fundamentals-pink, #eb55e6);
  --hook-surface: rgb(255 255 255 / 90%);
  display: grid;
  gap: 1.5rem;
  width: 100%;
  margin: 2.2rem 0 0;
}
.hook-row {
  display: flex;
  align-items: stretch;
  gap: 0.7rem;
}
.hook-row--response { justify-content: flex-start; }
.hook-row--failed { justify-content: center; }
.hook-end {
  display: flex;
  align-items: center;
  justify-content: center;
  min-width: 7.2rem;
  border-radius: 1rem;
  background: linear-gradient(110deg, rgb(121 84 246 / 13%), rgb(235 85 230 / 10%));
  color: var(--hook-ink);
  font-family: var(--slidev-font-mono);
  font-size: 1.15rem;
  font-weight: 700;
}
.hook-arrow {
  display: flex;
  align-items: center;
  color: var(--hook-purple);
  font-size: 1.7rem;
  font-weight: 800;
}
.hook-row--response .hook-arrow { color: var(--hook-pink); }
.hook-card {
  display: flex;
  flex: 1 1 0;
  flex-direction: column;
  justify-content: center;
  gap: 0.25rem;
  min-height: 5.6rem;
  padding: 0.6rem 1rem;
  border: 1px solid rgb(121 84 246 / 42%);
  border-radius: 1rem;
  background: var(--hook-surface);
  box-shadow: 0 0.55rem 1.45rem rgb(31 32 35 / 9%);
}
.hook-card code {
  padding: 0;
  background: transparent;
  color: var(--hook-purple);
  font-size: 1.2rem;
  font-weight: 700;
}
.hook-card small {
  color: #665f71;
  font-size: 1rem;
  font-weight: 600;
  line-height: 1.25;
}
.hook-card--response { border-color: rgb(235 85 230 / 48%); }
.hook-card--response code { color: #b731ae; }
.hook-card--handler { border-color: var(--hook-purple); background: var(--hook-purple); }
.hook-card--handler code, .hook-card--handler small { color: #fff; }
.hook-card--failed { flex: 0 1 26rem; border-color: #e4463b; }
.hook-card--failed code { color: #e4463b; }

html.dark .hook-pipeline { --hook-surface: rgb(35 34 42 / 92%); }
html.dark .hook-card { box-shadow: 0 0.55rem 1.45rem rgb(0 0 0 / 24%); }
html.dark .hook-card small { color: #b9b3c6; }
html.dark .hook-card--response code { color: var(--hook-pink); }
html.dark .hook-card--handler small { color: #fff; }
</style>
