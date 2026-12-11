<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

<script setup lang="ts">
import { useData, withBase } from 'vitepress';

// The pages of a part of the reference, grouped as in its sidebar.
const props = withDefaults(defineProps<{ sidebar?: string }>(), { sidebar: '/api/' });
const { theme } = useData();
const groups: { text: string; items: { text: string; link: string; items?: { text: string; link: string }[] }[] }[] =
    theme.value.sidebar?.[props.sidebar] ?? [];
</script>

<template>
  <div v-for="group in groups" :key="group.text">
    <h2>{{ group.text }}</h2>
    <ul>
      <li v-for="item in group.items" :key="item.link">
        <a :href="withBase(item.link)"><code>{{ item.text }}</code></a>
        <template v-if="item.items">
          (<template v-for="(cls, index) in item.items" :key="cls.link"><span v-if="index > 0">, </span><a :href="withBase(cls.link)">{{ cls.text }}</a></template>)
        </template>
      </li>
    </ul>
  </div>
</template>
