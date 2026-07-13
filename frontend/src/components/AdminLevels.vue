<template>
  <div>
    <div class="page-head admin-head">
      <div>
        <h1>等级配置管理</h1>
        <p>等级由累计经验自动计算，管理员只配置门槛、名称和展示说明，不直接修改学生经验。</p>
      </div>
      <a-space>
        <a-button @click="loadLevels">刷新</a-button>
        <a-button type="primary" @click="openCreate">新增等级</a-button>
      </a-space>
    </div>

    <a-alert
      class="mb16"
      type="info"
      show-icon
      message="配置生效规则"
      description="学生完成视频、题目、实验、游戏或代码资源获得经验后，系统会按 minExperience 最大且不超过累计经验的等级重新计算 level 和 levelName。"
    />

    <a-table :data-source="levels" row-key="id" :pagination="false">
      <a-table-column title="等级" data-index="level">
        <template #default="{ record }">
          <a-tag :color="record.badgeColor">Lv.{{ record.level }}</a-tag>
        </template>
      </a-table-column>
      <a-table-column title="等级名称" data-index="levelName" />
      <a-table-column title="最低经验" data-index="minExperience" />
      <a-table-column title="说明" data-index="description" />
      <a-table-column title="排序" data-index="sortOrder" />
      <a-table-column title="操作" width="190">
        <template #default="{ record }">
          <a-space>
            <a-button @click="openEdit(record)">编辑</a-button>
            <a-popconfirm title="删除后会重新计算学生等级，确定删除？" @confirm="removeLevel(record.id)">
              <a-button danger>删除</a-button>
            </a-popconfirm>
          </a-space>
        </template>
      </a-table-column>
    </a-table>

    <a-modal v-model:open="modalOpen" :title="editingId ? '编辑等级' : '新增等级'" @ok="saveLevel">
      <a-form layout="vertical">
        <a-form-item label="等级数字">
          <a-input-number v-model:value="form.level" :min="1" :max="99" style="width: 100%" />
        </a-form-item>
        <a-form-item label="等级名称">
          <a-input v-model:value="form.levelName" placeholder="如：进阶学习者" />
        </a-form-item>
        <a-form-item label="最低经验">
          <a-input-number v-model:value="form.minExperience" :min="0" style="width: 100%" />
        </a-form-item>
        <a-form-item label="徽标颜色">
          <a-select v-model:value="form.badgeColor" :options="colorOptions" />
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

const levels = ref<any[]>([])
const modalOpen = ref(false)
const editingId = ref<number | null>(null)
const form = reactive<any>({
  level: 1,
  levelName: '',
  minExperience: 0,
  badgeColor: 'blue',
  description: '',
  sortOrder: 0
})

const colorOptions = [
  { label: '蓝色', value: 'blue' },
  { label: '青色', value: 'cyan' },
  { label: '绿色', value: 'green' },
  { label: '橙色', value: 'orange' },
  { label: '紫色', value: 'purple' },
  { label: '红色', value: 'red' }
]

async function loadLevels() {
  const rows: any[] = await apiGet('/api/admin/levels')
  levels.value = rows.map(normalizeLevel)
}

function openCreate() {
  editingId.value = null
  const nextLevel = Math.max(0, ...levels.value.map((item) => item.level)) + 1
  Object.assign(form, {
    level: nextLevel,
    levelName: '',
    minExperience: nextLevel === 1 ? 0 : nextLevel * 300,
    badgeColor: 'blue',
    description: '',
    sortOrder: nextLevel
  })
  modalOpen.value = true
}

function openEdit(record: any) {
  editingId.value = record.id
  Object.assign(form, record)
  modalOpen.value = true
}

async function saveLevel() {
  if (!form.levelName?.trim()) {
    message.warning('请填写等级名称')
    return
  }
  if (editingId.value) {
    await apiPut(`/api/admin/levels/${editingId.value}`, form)
  } else {
    await apiPost('/api/admin/levels', form)
  }
  modalOpen.value = false
  message.success(editingId.value ? '等级已更新' : '等级已新增')
  await loadLevels()
}

async function removeLevel(id: number) {
  await apiDelete(`/api/admin/levels/${id}`)
  message.success('等级已删除，学生等级已重新计算')
  await loadLevels()
}

function normalizeLevel(row: any) {
  return {
    id: row.id ?? row.ID,
    level: row.level ?? row.LEVEL,
    levelName: row.levelName ?? row.LEVEL_NAME,
    minExperience: row.minExperience ?? row.MIN_EXPERIENCE,
    badgeColor: row.badgeColor ?? row.BADGE_COLOR ?? 'blue',
    description: row.description ?? row.DESCRIPTION ?? '',
    sortOrder: row.sortOrder ?? row.SORT_ORDER ?? 0
  }
}

onMounted(loadLevels)
</script>
