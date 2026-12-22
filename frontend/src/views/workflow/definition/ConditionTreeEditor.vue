<template>
  <div class="wf-cond-node">
    <template v-if="kind">
      <div class="wf-cond-row">
        <el-select
          :model-value="kind"
          size="small"
          class="wf-cond-logic"
          @update:model-value="changeKind"
        >
          <el-option
            v-for="item in GROUP_KINDS"
            :key="item"
            :label="GROUP_LABELS[item]"
            :value="item"
          />
        </el-select>
        <el-button
          v-if="kind !== 'not'"
          link
          type="primary"
          size="small"
          @click="addChild('condition')"
        >
          添加条件
        </el-button>
        <el-button
          v-if="kind !== 'not' && depth < 3"
          link
          type="primary"
          size="small"
          @click="addChild('all')"
        >
          添加且组
        </el-button>
        <el-button
          v-if="kind !== 'not' && depth < 3"
          link
          type="primary"
          size="small"
          @click="addChild('any')"
        >
          添加或组
        </el-button>
        <el-button
          v-if="depth > 1"
          link
          type="danger"
          size="small"
          @click="$emit('remove')"
        >
          删除
        </el-button>
      </div>
      <template v-if="kind === 'not'">
        <div class="wf-cond-child">
          <ConditionTreeEditor
            :node="node.not"
            :fields="fields"
            :depth="depth + 1"
            @update:node="(value) => emit('update:node', { not: value })"
            @remove="$emit('remove')"
          />
        </div>
      </template>
      <template v-else>
        <div
          v-for="(child, index) in node[kind]"
          :key="index"
          class="wf-cond-child"
        >
          <ConditionTreeEditor
            :node="child"
            :fields="fields"
            :depth="depth + 1"
            @update:node="(value) => updateChild(index, value)"
            @remove="removeChild(index)"
          />
        </div>
      </template>
    </template>
    <div
      v-else
      class="wf-cond-row"
    >
      <el-select
        :model-value="node.field"
        size="small"
        placeholder="变量"
        class="wf-cond-field"
        @update:model-value="(value) => updateLeaf({ field: value })"
      >
        <el-option
          v-for="item in fields"
          :key="item.name"
          :label="`${item.name} (${item.type})`"
          :value="item.name"
        />
      </el-select>
      <el-select
        :model-value="node.op"
        size="small"
        class="wf-cond-op"
        @update:model-value="(value) => updateLeaf({ op: value })"
      >
        <el-option
          v-for="item in CONDITION_OPS"
          :key="item"
          :label="OP_LABELS[item]"
          :value="item"
        />
      </el-select>
      <el-input
        v-if="multiValue"
        :model-value="valueText"
        size="small"
        class="wf-cond-value"
        :placeholder="kindLabel"
        @update:model-value="updateMultiValue"
      />
      <el-input
        v-else-if="needsValue"
        :model-value="node.value ?? ''"
        size="small"
        class="wf-cond-value"
        :type="fieldType === 'number' || fieldType === 'integer' ? 'number' : 'text'"
        @update:model-value="updateScalarValue"
      />
      <span
        v-else
        class="wf-cond-now-value"
      >
        无需值
      </span>
      <el-button
        link
        type="danger"
        size="small"
        @click="emit('remove')"
      >
        删除
      </el-button>
    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue'

import {
  CONDITION_OPS,
  GROUP_KINDS,
  GROUP_LABELS,
  OP_LABELS,
  createGroup,
  createLeaf,
  groupKind,
} from '@/api/workflow/config'

const props = defineProps({
  node: { type: Object, required: true },
  fields: { type: Array, default: () => [] },
  depth: { type: Number, default: 1 },
})
const emit = defineEmits(['update:node', 'remove'])

const kind = computed(() => groupKind(props.node))
const multiValue = computed(() => ['IN', 'NOT_IN', 'BETWEEN'].includes(props.node.op))
const needsValue = computed(() => !['IS_NULL', 'NOT_NULL'].includes(props.node.op))
const kindLabel = computed(() => (props.node.op === 'BETWEEN' ? '最小值,最大值' : '多个值用逗号分隔'))
const fieldType = computed(() => props.fields.find((item) => item.name === props.node.field)?.type ?? 'string')
const valueText = computed(() => {
  const value = props.node.value
  return Array.isArray(value) ? value.join(',') : value ?? ''
})

function changeKind(next) {
  if (next === 'not') {
    const first = kind.value === 'not' ? props.node.not : props.node[kind.value]?.[0]
    emit('update:node', { not: first ?? createLeaf(props.fields) })
    return
  }
  const child = kind.value === 'not' ? props.node.not : props.node[kind.value]?.[0] ?? createLeaf(props.fields)
  emit('update:node', { [next]: [child] })
}

function addChild(type) {
  const children = [...(props.node[kind.value] ?? [])]
  children.push(type === 'condition' ? createLeaf(props.fields) : createGroup(type, props.fields))
  emit('update:node', { ...props.node, [kind.value]: children })
}

function updateChild(index, child) {
  const children = [...(props.node[kind.value] ?? [])]
  children[index] = child
  emit('update:node', { ...props.node, [kind.value]: children })
}

function removeChild(index) {
  const children = [...(props.node[kind.value] ?? [])]
  children.splice(index, 1)
  emit('update:node', { ...props.node, [kind.value]: children })
}

function updateLeaf(patch) {
  emit('update:node', { ...props.node, ...patch })
}

function updateScalarValue(value) {
  if ((fieldType.value === 'number' || fieldType.value === 'integer') && value !== '') {
    const number = Number(value)
    updateLeaf({ value: Number.isNaN(number) ? value : number })
    return
  }
  updateLeaf({ value })
}

function updateMultiValue(value) {
  const items = String(value)
    .split(',')
    .map((item) => item.trim())
    .filter((item) => item !== '')
  const numeric = fieldType.value === 'number' || fieldType.value === 'integer'
  emit('update:node', {
    ...props.node,
    value: numeric ? items.map((item) => (Number.isNaN(Number(item)) ? item : Number(item))) : items,
  })
}
</script>

<style scoped>
.wf-cond-node {
  width: 100%;
}

.wf-cond-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  margin-bottom: 6px;
}

.wf-cond-child {
  margin-left: 16px;
  padding-left: 10px;
  border-left: 2px solid #e4e7ed;
}

.wf-cond-logic {
  width: 140px;
}

.wf-cond-field {
  width: 160px;
}

.wf-cond-op {
  width: 130px;
}

.wf-cond-value {
  width: 180px;
}

.wf-cond-now-value {
  color: #909399;
  font-size: 12px;
}
</style>
