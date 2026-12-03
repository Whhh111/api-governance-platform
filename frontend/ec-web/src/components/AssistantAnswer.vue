<template>
  <div class="answer-body">
    <component
      :is="block.tag"
      v-for="(block, index) in blocks"
      :key="index"
      :start="block.start"
    >
      <component
        :is="block.tag === 'ul' || block.tag === 'ol' ? 'li' : 'span'"
        v-for="(line, lineIndex) in block.lines"
        :key="lineIndex"
      >
        <template v-for="(part, partIndex) in line" :key="partIndex">
          <strong v-if="part.kind === 'bold'">{{ part.text }}</strong>
          <code v-else-if="part.kind === 'code'">{{ part.text }}</code>
          <sup v-else-if="part.kind === 'source'" class="answer-reference">{{ part.text }}</sup>
          <template v-else>{{ part.text }}</template>
        </template>
      </component>
    </component>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'

const props = defineProps<{ text: string; sourceNumbers: number[] }>()

type Part = { kind: 'text' | 'bold' | 'code' | 'source'; text: string }
type Block = { tag: 'p' | 'h3' | 'ul' | 'ol'; lines: Part[][]; start?: number }

function formatLine(text: string): Part[] {
  return text.split(/(\*\*[^*\n]+\*\*|`[^`\n]+`|\[\d+\])/g).filter(Boolean).map((part) => {
    if (part.startsWith('**') && part.endsWith('**') && part.length > 4) return { kind: 'bold', text: part.slice(2, -2) }
    if (part.startsWith('`') && part.endsWith('`') && part.length > 2) return { kind: 'code', text: part.slice(1, -1) }
    const source = /^\[(\d+)\]$/.exec(part)
    if (source && props.sourceNumbers.includes(Number(source[1]))) return { kind: 'source', text: part }
    return { kind: 'text', text: part }
  })
}

const blocks = computed(() => {
  const result: Block[] = []
  let current: Block | undefined
  for (const rawLine of props.text.split(/\r?\n/)) {
    const line = rawLine.trim()
    if (!line) {
      current = undefined
      continue
    }
    const heading = /^#{1,6}\s+(.+)$/.exec(line)
    const item = /^(?:[-+*]|(\d+)[.)])\s+(.+)$/.exec(line)
    const tag = heading ? 'h3' : item ? (item[1] ? 'ol' : 'ul') : 'p'
    if (!current || current.tag !== tag || tag === 'h3') {
      current = { tag, lines: [], start: item?.[1] ? Number(item[1]) : undefined }
      result.push(current)
    }
    current.lines.push(formatLine(heading?.[1] ?? item?.[2] ?? line))
  }
  return result
})
</script>

<style scoped>
.answer-body { display: grid; gap: 8px; overflow-wrap: anywhere; }
.answer-body :is(p, h3, ul, ol) { margin: 0; }
.answer-body h3 { color: var(--color-text-primary); font-size: 1em; }
.answer-body :is(ul, ol) { padding-inline-start: 1.4em; }
.answer-body li + li { margin-top: 3px; }
.answer-body p > span { display: block; }
.answer-body code { padding: 1px 4px; border-radius: 4px; background: #f2f3f6; color: #45445b; font-family: var(--font-mono); font-size: .88em; }
.answer-reference { margin-inline: 2px; color: #9c3829; font-size: .75em; font-weight: 700; }
</style>
