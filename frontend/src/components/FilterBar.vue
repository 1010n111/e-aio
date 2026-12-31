<template>
  <el-form
    inline
    class="filter-bar"
    @submit.prevent="$emit('query')"
  >
    <slot />
    <el-form-item>
      <el-button
        class="search-btn"
        type="primary"
        :loading="loading"
        @click="$emit('query')"
      >
        查询
      </el-button>
      <el-button
        class="reset-btn"
        :disabled="loading"
        @click="$emit('reset')"
      >
        重置
      </el-button>
      <slot name="actions" />
    </el-form-item>
  </el-form>
</template>

<script setup>
defineProps({
  loading: {
    type: Boolean,
    default: false,
  },
})

defineEmits(['query', 'reset'])
</script>
