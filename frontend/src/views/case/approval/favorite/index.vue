<script setup lang="ts">
import { useRoute } from 'vue-router';

import DocumentCenter from '#/views/document/center/index.vue';

const route = useRoute();
</script>

<template>
  <DocumentCenter :key="route.fullPath" />
</template>
