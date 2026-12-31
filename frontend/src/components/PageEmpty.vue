<template>
  <div class="page-empty">
    <el-empty
      :description="description"
      :image-size="64"
    >
      <p
        v-if="hint"
        class="page-empty__hint"
      >
        {{ hint }}
      </p>
      <slot name="action" />
    </el-empty>
  </div>
</template>

<script setup>
defineProps({
  description: {
    type: String,
    required: true,
  },
  hint: {
    type: String,
    default: '',
  },
})
</script>
