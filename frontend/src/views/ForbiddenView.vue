<template>
  <el-card shadow="never">
    <template #header>无权限访问</template>
    <el-result
      icon="warning"
      title="403"
      sub-title="当前账号没有访问该页面的权限，请联系管理员分配角色或权限点。"
    >
      <template #extra>
        <el-button
          type="primary"
          @click="router.push('/')"
        >
          返回工作台
        </el-button>
      </template>
    </el-result>
  </el-card>
</template>

<script setup>
import { useRouter } from 'vue-router'

const router = useRouter()
</script>
