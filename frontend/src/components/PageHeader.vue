<template>
  <div class="page-header">
    <h2 class="page-header__title">{{ title }}</h2>
    <div class="page-header__actions">
      <slot name="actions" />
    </div>
  </div>
</template>

<script setup>
defineProps({
  title: {
    type: String,
    required: true,
  },
})
</script>
