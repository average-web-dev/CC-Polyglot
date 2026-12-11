<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { useData } from 'vitepress';
import { LANGUAGE_KEY, applyLanguage } from './language';

const { theme } = useData();
const languages: { id: string; label: string }[] = theme.value.languages ?? [];
const current = ref(languages[0]?.id ?? '');

onMounted(() => {
    current.value = document.documentElement.dataset.lang ?? current.value;
});

function choose(id: string) {
    current.value = id;
    try { localStorage.setItem(LANGUAGE_KEY, id); } catch { /* storage may be blocked */ }
    applyLanguage(id, languages);
}
</script>

<template>
  <div v-if="languages.length > 0" class="language-switch" role="radiogroup" aria-label="Language of the code">
    <button
      v-for="language in languages" :key="language.id" type="button" role="radio"
      :aria-checked="current === language.id" :class="{ active: current === language.id }"
      @click="choose(language.id)">{{ language.label }}</button>
  </div>
</template>

<style scoped>
.language-switch {
  display: flex;
  margin-left: 12px;
  border: 1px solid var(--vp-c-divider);
  border-radius: 8px;
  overflow: hidden;
}
.language-switch button {
  padding: 0 10px;
  font-size: 13px;
  line-height: 28px;
  color: var(--vp-c-text-2);
}
.language-switch button.active {
  color: var(--vp-c-brand-1);
  background: var(--vp-c-default-soft);
}
</style>
