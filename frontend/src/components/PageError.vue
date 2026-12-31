<template>
  <div
    class="page-error"
    role="alert"
  >
    <div class="page-error__body">
      <strong class="page-error__title">{{ title }}</strong>
      <span>{{ message }}</span>
    </div>
    <el-button
      v-if="retry"
      class="page-error__retry"
      size="small"
      type="danger"
      plain
      @click="$emit('retry')"
    >
      重试
    </el-button>
  </div>
</template>

<script setup>
defineProps({
  title: {
    type: String,
    default: '加载失败',
  },
  message: {
    type: String,
    required: true,
  },
  retry: {
    type: Boolean,
    default: true,
  },
})

defineEmits(['retry'])
</script>
