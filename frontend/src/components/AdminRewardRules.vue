<template>
  <div>
    <div class="page-head admin-head">
      <div>
        <h1>经验奖励规则</h1>
        <p>配置各类课程资源的默认经验、启用状态和是否只奖励一次。资源单独填写经验时优先使用资源自身配置。</p>
      </div>
      <a-space>
        <a-button @click="loadRules">刷新</a-button>
        <a-button type="primary" @click="openCreate">新增规则</a-button>
      </a-space>
    </div>

    <a-alert
      class="mb16"
      type="info"
      show-icon
      message="发放规则"
      description="视频观看到 100%、题目答对、实验/游戏/代码完成后才会进入发奖判断；答错不扣经验。关闭某类规则后，学生仍可完成资源，但不增加经验。"
    />

    <a-table :data-source="rules" row-key="id" :pagination="false">
      <a-table-column title="资源类型" data-index="resourceType">
        <template #default="{ record }">
          <a-tag :color="typeColor(record.resourceType)">{{ typeLabel(record.resourceType) }}</a-tag>
        </template>
      </a-table-column>
      <a-table-column title="默认经验" data-index="defaultExperience" />
      <a-table-column title="只奖励一次">
        <template #default="{ record }">
          <a-tag :color="record.rewardOnce ? 'green' : 'orange'">{{ record.rewardOnce ? '是' : '否' }}</a-tag>
        </template>
      </a-table-column>
      <a-table-column title="状态">
        <template #default="{ record }">
          <a-tag :color="record.enabled ? 'green' : 'red'">{{ record.enabled ? '启用' : '停用' }}</a-tag>
        </template>
      </a-table-column>
      <a-table-column title="说明" data-index="description" />
      <a-table-column title="排序" data-index="sortOrder" />
      <a-table-column title="操作" width="190">
        <template #default="{ record }">
          <a-space>
            <a-button @click="openEdit(record)">编辑</a-button>
            <a-popconfirm title="删除后该类型新增资源默认经验将回落为 0，确定删除？" @confirm="removeRule(record.id)">
              <a-button danger>删除</a-button>
            </a-popconfirm>
          </a-space>
        </template>
      </a-table-column>
    </a-table>

    <a-modal v-model:open="modalOpen" :title="editingId ? '编辑奖励规则' : '新增奖励规则'" @ok="saveRule">
      <a-form layout="vertical">
        <a-form-item label="资源类型">
          <a-select v-model:value="form.resourceType" :options="typeOptions" />
        </a-form-item>
        <a-form-item label="默认经验">
          <a-input-number v-model:value="form.defaultExperience" :min="0" :max="9999" style="width: 100%" />
        </a-form-item>
        <a-form-item label="只奖励一次">
          <a-switch v-model:checked="form.rewardOnce" checked-children="是" un-checked-children="否" />
        </a-form-item>
        <a-form-item label="启用奖励">
          <a-switch v-model:checked="form.enabled" checked-children="启用" un-checked-children="停用" />
        </a-form-item>
        <a-form-item label="说明">
          <a-textarea v-model:value="form.description" :rows="3" />
        </a-form-item>
        <a-form-item label="排序">
          <a-input-number v-model:value="form.sortOrder" style="width: 100%" />
        </a-form-item>
      </a-form>
    </a-modal>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { message } from 'ant-design-vue'
import { apiDelete, apiGet, apiPost, apiPut } from '../api'

const rules = ref<any[]>([])
const modalOpen = ref(false)
const editingId = ref<number | null>(null)
const form = reactive<any>({
  resourceType: 'VIDEO',
  defaultExperience: 20,
  rewardOnce: true,
  enabled: true,
  description: '',
  sortOrder: 1
})

const typeOptions = [
  { label: '视频', value: 'VIDEO' },
  { label: '题目', value: 'QUESTION' },
  { label: 'Notebook 实验', value: 'LAB' },
  { label: '游戏', value: 'GAME' },
  { label: '代码', value: 'CODE' }
]

async function loadRules() {
  const rows: any[] = await apiGet('/api/admin/reward-rules')
  rules.value = rows.map(normalizeRule)
}

function openCreate() {
  editingId.value = null
  const used = new Set(rules.value.map((item) => item.resourceType))
  const next = typeOptions.find((item) => !used.has(item.value))?.value || 'VIDEO'
  Object.assign(form, {
    resourceType: next,
    defaultExperience: next === 'LAB' ? 35 : next === 'GAME' ? 25 : next === 'CODE' ? 15 : next === 'QUESTION' ? 10 : 20,
    rewardOnce: true,
    enabled: true,
    description: '',
    sortOrder: rules.value.length + 1
  })
  modalOpen.value = true
}

function openEdit(record: any) {
  editingId.value = record.id
  Object.assign(form, record)
  modalOpen.value = true
}

async function saveRule() {
  if (!form.resourceType) {
    message.warning('请选择资源类型')
    return
  }
  if (editingId.value) {
    await apiPut(`/api/admin/reward-rules/${editingId.value}`, form)
  } else {
    await apiPost('/api/admin/reward-rules', form)
  }
  modalOpen.value = false
  message.success(editingId.value ? '奖励规则已更新' : '奖励规则已新增')
  await loadRules()
}

async function removeRule(id: number) {
  await apiDelete(`/api/admin/reward-rules/${id}`)
  message.success('奖励规则已删除')
  await loadRules()
}

function normalizeRule(row: any) {
  return {
    id: row.id ?? row.ID,
    resourceType: row.resourceType ?? row.RESOURCE_TYPE,
    defaultExperience: row.defaultExperience ?? row.DEFAULT_EXPERIENCE ?? 0,
    rewardOnce: boolValue(row.rewardOnce ?? row.REWARD_ONCE),
    enabled: boolValue(row.enabled ?? row.ENABLED),
    description: row.description ?? row.DESCRIPTION ?? '',
    sortOrder: row.sortOrder ?? row.SORT_ORDER ?? 0
  }
}

function boolValue(value: any) {
  return value === true || value === 1 || value === '1' || value === 'TRUE' || value === 'true'
}

function typeLabel(type: string) {
  return typeOptions.find((item) => item.value === type)?.label || type
}

function typeColor(type: string) {
  return ({ VIDEO: 'blue', QUESTION: 'purple', LAB: 'cyan', GAME: 'orange', CODE: 'green' } as any)[type] || 'default'
}

onMounted(loadRules)
</script>
