<template>
  <div>
    <div class="page-head admin-head">
      <div>
        <h1>系统配置</h1>
        <p>集中维护 AI 服务、JupyterHub、文件上传、邮箱验证码和 JWT 等平台运营配置。</p>
      </div>
      <a-space>
        <a-button @click="loadSettings">刷新</a-button>
        <a-button type="primary" @click="saveSettings">保存配置</a-button>
      </a-space>
    </div>

    <a-alert
      class="mb16"
      type="warning"
      show-icon
      message="运行时说明"
      description="这里保存的是后台可维护的运营配置。生产环境中的密钥、数据库连接和服务启动参数仍建议通过环境变量或 application 配置文件管理。"
    />

    <a-tabs v-model:activeKey="activeGroup">
      <a-tab-pane v-for="group in groupedSettings" :key="group.key" :tab="groupLabel(group.key)">
        <a-card>
          <a-form layout="vertical">
            <a-row :gutter="16">
              <a-col v-for="setting in group.items" :key="setting.settingKey" :span="12">
                <a-form-item :label="setting.settingLabel">
                  <template v-if="setting.valueType === 'BOOLEAN'">
                    <a-switch
                      :checked="setting.settingValue === 'true'"
                      :disabled="!setting.editable"
                      checked-children="启用"
                      un-checked-children="关闭"
                      @change="updateBooleanSetting(setting, $event)"
                    />
                  </template>
                  <template v-else-if="setting.valueType === 'NUMBER'">
                    <a-input-number v-model:value="setting.settingValue" :disabled="!setting.editable" style="width: 100%" />
                  </template>
                  <template v-else>
                    <a-input v-model:value="setting.settingValue" :disabled="!setting.editable" />
                  </template>
                  <div class="setting-help">{{ setting.description }}</div>
                  <a-tag v-if="!setting.editable" color="orange">只读</a-tag>
                </a-form-item>
              </a-col>
            </a-row>
          </a-form>
        </a-card>
      </a-tab-pane>
    </a-tabs>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { message } from 'ant-design-vue'
import { apiGet, apiPut } from '../api'

const settings = ref<any[]>([])
const activeGroup = ref('AI')

const groupedSettings = computed(() => {
  const groups = new Map<string, any[]>()
  for (const item of settings.value) {
    if (!groups.has(item.settingGroup)) {
      groups.set(item.settingGroup, [])
    }
    groups.get(item.settingGroup)?.push(item)
  }
  return Array.from(groups.entries()).map(([key, items]) => ({ key, items }))
})

async function loadSettings() {
  const rows: any[] = await apiGet('/api/admin/settings')
  settings.value = rows.map(normalizeSetting)
  activeGroup.value = settings.value[0]?.settingGroup || 'AI'
}

async function saveSettings() {
  const payload = {
    settings: settings.value
      .filter((item) => item.editable)
      .map((item) => ({
        settingKey: item.settingKey,
        settingValue: String(item.settingValue ?? '')
      }))
  }
  const result: any = await apiPut('/api/admin/settings', payload)
  settings.value = (result.settings || []).map(normalizeSetting)
  message.success(`已保存 ${result.updated || 0} 项配置`)
}

function normalizeSetting(row: any) {
  return {
    id: row.id ?? row.ID,
    settingGroup: row.settingGroup ?? row.SETTING_GROUP,
    settingKey: row.settingKey ?? row.SETTING_KEY,
    settingLabel: row.settingLabel ?? row.SETTING_LABEL,
    settingValue: row.settingValue ?? row.SETTING_VALUE ?? '',
    valueType: row.valueType ?? row.VALUE_TYPE ?? 'TEXT',
    editable: boolValue(row.editable ?? row.EDITABLE),
    description: row.description ?? row.DESCRIPTION ?? '',
    sortOrder: row.sortOrder ?? row.SORT_ORDER ?? 0
  }
}

function boolValue(value: any) {
  return value === true || value === 1 || value === '1' || value === 'TRUE' || value === 'true'
}

function updateBooleanSetting(setting: any, checked: boolean) {
  setting.settingValue = checked ? 'true' : 'false'
}

function groupLabel(group: string) {
  return ({
    AI: 'AI 服务',
    JUPYTER: '实验服务',
    UPLOAD: '文件上传',
    EMAIL: '邮箱验证码',
    SECURITY: '认证安全'
  } as any)[group] || group
}

onMounted(loadSettings)
</script>
