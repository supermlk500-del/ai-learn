<template>
  <section class="admin-content-page">
    <header class="admin-page-head">
      <div>
        <h1>游戏资源管理</h1>
        <p>{{ definitions.length }} 个游戏 · 版本发布不覆盖历史记录</p>
      </div>
      <a-button type="primary" :icon="h(UploadOutlined)" @click="uploadOpen = true">上传游戏包</a-button>
    </header>

    <a-table :data-source="definitions" :loading="loading" row-key="id" :pagination="false" size="middle">
      <a-table-column title="游戏编码" data-index="gameCode" width="190" />
      <a-table-column title="名称" data-index="name" />
      <a-table-column title="运行方式" width="110">
        <template #default="{ record }">{{ record.runtime === 'SERVICE' ? '独立服务' : '静态网页' }}</template>
      </a-table-column>
      <a-table-column title="当前版本" data-index="activeVersion" width="110" />
      <a-table-column title="及格分" data-index="passScore" width="80" />
      <a-table-column title="状态" width="90">
        <template #default="{ record }"><a-tag>{{ record.status === 'PUBLISHED' ? '已发布' : '草稿' }}</a-tag></template>
      </a-table-column>
      <a-table-column title="操作" width="140" fixed="right">
        <template #default="{ record }">
          <a-space>
            <a-button type="text" :icon="h(PlayCircleOutlined)" title="预览" :disabled="!record.activeVersionId" @click="previewGame(record.resourceId)" />
            <a-button type="text" :icon="h(HistoryOutlined)" title="版本" @click="openVersions(record)" />
            <a-popconfirm title="物理删除游戏、全部版本文件和学习记录？" @confirm="removeDefinition(record.id)">
              <a-button type="text" danger :icon="h(DeleteOutlined)" title="删除" />
            </a-popconfirm>
          </a-space>
        </template>
      </a-table-column>
    </a-table>

    <a-modal v-model:open="uploadOpen" title="上传标准游戏包" :footer="null" width="620px">
      <a-form layout="vertical">
        <a-form-item label="绑定课程章节" required>
          <a-select v-model:value="uploadChapterId" show-search :options="chapterOptions" />
        </a-form-item>
        <a-upload-dragger accept=".zip" :before-upload="uploadPackage" :show-upload-list="false">
          <p class="ant-upload-drag-icon"><InboxOutlined /></p>
          <p class="ant-upload-text">上传根目录含 game-manifest.json 的 ZIP</p>
        </a-upload-dragger>
        <a-progress v-if="uploading" class="upload-progress" :percent="99" status="active" />
      </a-form>
    </a-modal>

    <a-drawer v-model:open="versionsOpen" :title="`${activeDefinition?.name || ''} · 版本`" width="720">
      <a-table :data-source="activeDefinition?.versions || []" row-key="id" :pagination="false" size="small">
        <a-table-column title="版本" data-index="version" width="100" />
        <a-table-column title="运行方式" data-index="runtime" width="100" />
        <a-table-column title="入口" data-index="entryPath" ellipsis />
        <a-table-column title="摘要" data-index="packageHash" ellipsis width="160" />
        <a-table-column title="状态" data-index="status" width="90" />
        <a-table-column title="操作" width="130">
          <template #default="{ record }">
            <a-space>
              <a-button
                type="link"
                :disabled="record.id === activeDefinition.activeVersionId"
                @click="activateVersion(activeDefinition.id, record.id)"
              >启用</a-button>
              <a-popconfirm
                title="物理删除该版本文件？"
                @confirm="removeVersion(activeDefinition.id, record.id)"
              >
                <a-button type="link" danger :disabled="record.id === activeDefinition.activeVersionId">删除</a-button>
              </a-popconfirm>
            </a-space>
          </template>
        </a-table-column>
      </a-table>
    </a-drawer>
  </section>
</template>

<script setup lang="ts">
import { computed, h, onMounted, ref } from 'vue'
import { message } from 'ant-design-vue'
import { DeleteOutlined, HistoryOutlined, InboxOutlined, PlayCircleOutlined, UploadOutlined } from '@ant-design/icons-vue'
import { apiDelete, apiGet, apiPost, apiUpload } from '../api'

const props = defineProps<{ courses: any[] }>()
const definitions = ref<any[]>([])
const loading = ref(false)
const uploading = ref(false)
const uploadOpen = ref(false)
const versionsOpen = ref(false)
const uploadChapterId = ref<number | null>(null)
const activeDefinition = ref<any>(null)

const chapterOptions = computed(() => props.courses.flatMap((course) =>
  (course.chapters || []).map((chapter: any) => ({
    label: `${course.title} / ${chapter.title}`,
    value: chapter.id
  }))
))

onMounted(loadDefinitions)

async function loadDefinitions() {
  loading.value = true
  try {
    definitions.value = await apiGet('/api/admin/game-packages')
    if (!uploadChapterId.value) uploadChapterId.value = chapterOptions.value[0]?.value || null
    if (activeDefinition.value) {
      activeDefinition.value = definitions.value.find((item) => item.id === activeDefinition.value.id) || null
    }
  } finally {
    loading.value = false
  }
}

async function uploadPackage(file: File) {
  if (!uploadChapterId.value) {
    message.warning('请先选择课程章节')
    return false
  }
  const data = new FormData()
  data.append('file', file)
  data.append('chapterId', String(uploadChapterId.value))
  uploading.value = true
  try {
    const result: any = await apiUpload('/api/admin/game-packages/import', data)
    message.success(`${result.gameCode} v${result.version} 已通过校验并保存为草稿`)
    uploadOpen.value = false
    await loadDefinitions()
    const definition = definitions.value.find((item) => item.id === result.definitionId)
    if (definition) openVersions(definition)
  } catch (error: any) {
    message.error(error?.message || '游戏包上传失败')
  } finally {
    uploading.value = false
  }
  return false
}

function openVersions(record: any) {
  activeDefinition.value = record
  versionsOpen.value = true
}

async function activateVersion(definitionId: number, versionId: number) {
  await apiPost(`/api/admin/game-packages/${definitionId}/versions/${versionId}/activate`)
  message.success('游戏版本已启用')
  await loadDefinitions()
}

async function removeVersion(definitionId: number, versionId: number) {
  await apiDelete(`/api/admin/game-packages/${definitionId}/versions/${versionId}`)
  message.success('游戏版本和文件已物理删除')
  await loadDefinitions()
}

async function removeDefinition(definitionId: number) {
  await apiDelete(`/api/admin/game-packages/${definitionId}`)
  message.success('游戏、版本文件和相关学习记录已物理删除')
  await loadDefinitions()
}

async function previewGame(resourceId: number) {
  const launch: any = await apiGet(`/api/learning/games/${resourceId}/launch`)
  window.open(launch.launchUrl, '_blank', 'noopener,noreferrer')
}
</script>

<style scoped>
.admin-content-page { display: grid; gap: 18px; }
.admin-page-head { display: flex; align-items: center; justify-content: space-between; gap: 20px; }
.admin-page-head h1 { margin: 0; font-size: 24px; }
.admin-page-head p { margin: 4px 0 0; color: #64748b; }
.upload-progress { margin-top: 16px; }
@media (max-width: 720px) {
  .admin-page-head { align-items: stretch; flex-direction: column; }
}
</style>
