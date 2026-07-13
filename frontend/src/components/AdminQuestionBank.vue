<template>
  <section class="admin-content-page">
    <header class="admin-page-head">
      <div>
        <h1>题库管理</h1>
        <p>{{ questions.length }} 道题目 · {{ sets.length }} 个题组</p>
      </div>
      <a-space>
        <a-button :icon="h(DownloadOutlined)" @click="downloadTemplate">下载模板</a-button>
        <a-button type="primary" :icon="h(PlusOutlined)" @click="openQuestionCreate">新建题目</a-button>
      </a-space>
    </header>

    <a-tabs v-model:active-key="activeTab">
      <a-tab-pane key="questions" tab="题目">
        <div class="filter-row">
          <a-input-search v-model:value="keyword" allow-clear placeholder="搜索编码、题干或知识点" @search="loadQuestions" />
          <a-select v-model:value="typeFilter" allow-clear placeholder="全部题型" :options="typeOptions" @change="loadQuestions" />
          <a-select v-model:value="statusFilter" allow-clear placeholder="全部状态" :options="statusOptions" @change="loadQuestions" />
        </div>
        <a-table :data-source="questions" :loading="loading" row-key="id" :pagination="{ pageSize: 12 }" size="middle">
          <a-table-column title="编码" data-index="questionCode" width="150" />
          <a-table-column title="题型" width="90">
            <template #default="{ record }">{{ typeName(record.questionType) }}</template>
          </a-table-column>
          <a-table-column title="题干" data-index="stem" ellipsis />
          <a-table-column title="知识点" data-index="knowledgePoints" ellipsis width="170" />
          <a-table-column title="难度" width="75">
            <template #default="{ record }">Lv.{{ record.difficulty }}</template>
          </a-table-column>
          <a-table-column title="状态" width="90">
            <template #default="{ record }"><a-tag>{{ statusName(record.status) }}</a-tag></template>
          </a-table-column>
          <a-table-column title="操作" width="120" fixed="right">
            <template #default="{ record }">
              <a-space>
                <a-button type="text" :icon="h(EditOutlined)" title="编辑" @click="openQuestionEdit(record)" />
                <a-popconfirm title="物理删除该题目并解除所有题组关联？" @confirm="removeQuestion(record.id)">
                  <a-button type="text" danger :icon="h(DeleteOutlined)" title="删除" />
                </a-popconfirm>
              </a-space>
            </template>
          </a-table-column>
        </a-table>
      </a-tab-pane>

      <a-tab-pane key="sets" tab="题组">
        <div class="tab-actions">
          <a-button type="primary" :icon="h(PlusOutlined)" @click="openSetCreate">新建题组</a-button>
        </div>
        <a-table :data-source="sets" :loading="loading" row-key="id" :pagination="false" size="middle">
          <a-table-column title="题组编码" data-index="setCode" width="180" />
          <a-table-column title="题组名称" data-index="title" />
          <a-table-column title="课程 / 章节" width="260">
            <template #default="{ record }">{{ record.courseTitle }} / {{ record.chapterTitle }}</template>
          </a-table-column>
          <a-table-column title="模式" width="90">
            <template #default="{ record }">{{ record.mode === 'RANDOM' ? '随机' : '顺序' }}</template>
          </a-table-column>
          <a-table-column title="题数" data-index="questionCount" width="70" />
          <a-table-column title="及格分" data-index="passScore" width="80" />
          <a-table-column title="状态" width="90">
            <template #default="{ record }"><a-tag>{{ statusName(record.status) }}</a-tag></template>
          </a-table-column>
          <a-table-column title="操作" width="120" fixed="right">
            <template #default="{ record }">
              <a-space>
                <a-button type="text" :icon="h(EditOutlined)" title="编辑" @click="openSetEdit(record.id)" />
                <a-popconfirm title="物理删除题组和对应课程入口？题目本身保留。" @confirm="removeSet(record.id)">
                  <a-button type="text" danger :icon="h(DeleteOutlined)" title="删除" />
                </a-popconfirm>
              </a-space>
            </template>
          </a-table-column>
        </a-table>
      </a-tab-pane>

      <a-tab-pane key="import" tab="批量导入">
        <div class="import-layout">
          <a-upload-dragger
            accept=".xlsx,.zip"
            :before-upload="previewImport"
            :show-upload-list="false"
          >
            <p class="ant-upload-drag-icon"><InboxOutlined /></p>
            <p class="ant-upload-text">上传 XLSX，或上传含 questions.xlsx 与 assets/ 的 ZIP</p>
          </a-upload-dragger>

          <div v-if="importPreview" class="import-report">
            <a-descriptions bordered size="small" :column="2">
              <a-descriptions-item label="文件">{{ importPreview.originalName }}</a-descriptions-item>
              <a-descriptions-item label="校验">{{ importPreview.valid ? '通过' : '未通过' }}</a-descriptions-item>
              <a-descriptions-item label="题组">{{ importPreview.questionSetCount }}</a-descriptions-item>
              <a-descriptions-item label="题目">{{ importPreview.questionCount }}</a-descriptions-item>
            </a-descriptions>
            <a-alert
              v-if="importPreview.errors?.length"
              type="error"
              show-icon
              :message="`发现 ${importPreview.errors.length} 个错误`"
            >
              <template #description>
                <div v-for="(item, index) in importPreview.errors" :key="index">
                  {{ item.sheet }} 第 {{ item.row || '-' }} 行：{{ item.message }}
                </div>
              </template>
            </a-alert>
            <a-alert
              v-if="importPreview.warnings?.length"
              type="warning"
              show-icon
              :message="`发现 ${importPreview.warnings.length} 个覆盖提醒`"
            />
            <div class="commit-row">
              <a-checkbox v-model:checked="overwrite" :disabled="!importPreview.warnings?.length">覆盖相同编码</a-checkbox>
              <a-button
                type="primary"
                :disabled="!importPreview.valid || (importPreview.warnings?.length && !overwrite)"
                :loading="committing"
                @click="commitImport"
              >确认导入草稿</a-button>
            </div>
          </div>
        </div>
      </a-tab-pane>
    </a-tabs>

    <a-modal
      v-model:open="questionModal"
      :title="editingQuestionId ? '编辑题目' : '新建题目'"
      width="760px"
      :confirm-loading="saving"
      @ok="saveQuestion"
    >
      <a-form layout="vertical">
        <div class="form-grid">
          <a-form-item label="题目编码" required><a-input v-model:value="questionForm.questionCode" /></a-form-item>
          <a-form-item label="题型" required><a-select v-model:value="questionForm.questionType" :options="typeOptions" /></a-form-item>
          <a-form-item label="课程" required><a-select v-model:value="questionForm.courseId" :options="courseOptions" @change="questionForm.chapterId = null" /></a-form-item>
          <a-form-item label="章节" required><a-select v-model:value="questionForm.chapterId" :options="questionChapterOptions" /></a-form-item>
        </div>
        <a-form-item label="题干" required><a-textarea v-model:value="questionForm.stem" :rows="3" /></a-form-item>
        <div v-if="['SINGLE', 'MULTIPLE'].includes(questionForm.questionType)" class="option-grid">
          <a-form-item v-for="key in optionKeys" :key="key" :label="`选项 ${key}`" :required="['A', 'B'].includes(key)">
            <a-input v-model:value="questionForm.optionValues[key]" />
          </a-form-item>
        </div>
        <a-form-item label="正确答案" required>
          <a-input v-model:value="questionForm.correctAnswer" :placeholder="answerPlaceholder(questionForm.questionType)" />
        </a-form-item>
        <a-form-item label="解析"><a-textarea v-model:value="questionForm.explanation" :rows="3" /></a-form-item>
        <div class="form-grid three">
          <a-form-item label="难度"><a-input-number v-model:value="questionForm.difficulty" :min="1" :max="5" /></a-form-item>
          <a-form-item label="首次答对经验"><a-input-number v-model:value="questionForm.experience" :min="0" /></a-form-item>
          <a-form-item label="状态"><a-select v-model:value="questionForm.status" :options="statusOptions" /></a-form-item>
        </div>
        <a-form-item label="知识点"><a-input v-model:value="questionForm.knowledgePoints" placeholder="多个知识点用 | 分隔" /></a-form-item>
      </a-form>
    </a-modal>

    <a-modal
      v-model:open="setModal"
      :title="editingSetId ? '编辑题组' : '新建题组'"
      width="760px"
      :confirm-loading="saving"
      @ok="saveSet"
    >
      <a-form layout="vertical">
        <div class="form-grid">
          <a-form-item label="题组编码" required><a-input v-model:value="setForm.setCode" /></a-form-item>
          <a-form-item label="题组名称" required><a-input v-model:value="setForm.title" /></a-form-item>
          <a-form-item label="课程" required><a-select v-model:value="setForm.courseId" :options="courseOptions" @change="setForm.chapterId = null" /></a-form-item>
          <a-form-item label="章节" required><a-select v-model:value="setForm.chapterId" :options="setChapterOptions" /></a-form-item>
          <a-form-item label="出题模式"><a-select v-model:value="setForm.mode" :options="modeOptions" /></a-form-item>
          <a-form-item label="随机抽题数"><a-input-number v-model:value="setForm.drawCount" :min="0" /></a-form-item>
          <a-form-item label="及格分"><a-input-number v-model:value="setForm.passScore" :min="0" :max="100" /></a-form-item>
          <a-form-item label="状态"><a-select v-model:value="setForm.status" :options="statusOptions" /></a-form-item>
        </div>
        <a-form-item label="题目">
          <a-select
            v-model:value="setForm.questionIds"
            mode="multiple"
            show-search
            :filter-option="filterQuestionOption"
            :options="questionSelectOptions"
            placeholder="选择题目；一道题可以加入多个题组"
          />
        </a-form-item>
      </a-form>
    </a-modal>
  </section>
</template>

<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue'
import { message } from 'ant-design-vue'
import { DeleteOutlined, DownloadOutlined, EditOutlined, InboxOutlined, PlusOutlined } from '@ant-design/icons-vue'
import { apiDelete, apiDownload, apiGet, apiPost, apiPut, apiUpload } from '../api'

const props = defineProps<{ courses: any[] }>()
const activeTab = ref('questions')
const loading = ref(false)
const saving = ref(false)
const committing = ref(false)
const questions = ref<any[]>([])
const sets = ref<any[]>([])
const keyword = ref('')
const typeFilter = ref<string | undefined>()
const statusFilter = ref<string | undefined>()
const questionModal = ref(false)
const setModal = ref(false)
const editingQuestionId = ref<number | null>(null)
const editingSetId = ref<number | null>(null)
const importPreview = ref<any>(null)
const overwrite = ref(false)
const optionKeys = ['A', 'B', 'C', 'D']

const questionForm = reactive<any>({})
const setForm = reactive<any>({})

const typeOptions = [
  { label: '单选题', value: 'SINGLE' },
  { label: '多选题', value: 'MULTIPLE' },
  { label: '判断题', value: 'TRUE_FALSE' },
  { label: '填空题', value: 'FILL_BLANK' }
]
const statusOptions = [
  { label: '草稿', value: 'DRAFT' },
  { label: '已发布', value: 'PUBLISHED' },
  { label: '已停用', value: 'DISABLED' }
]
const modeOptions = [
  { label: '固定顺序', value: 'ORDERED' },
  { label: '随机抽题', value: 'RANDOM' }
]
const courseOptions = computed(() => props.courses.map((course) => ({ label: course.title, value: course.id })))
const questionChapterOptions = computed(() => chaptersFor(questionForm.courseId))
const setChapterOptions = computed(() => chaptersFor(setForm.courseId))
const questionSelectOptions = computed(() => questions.value
  .filter((question) => !setForm.courseId || question.courseId === setForm.courseId)
  .map((question) => ({ label: `${question.questionCode} · ${question.stem}`, value: question.id })))

onMounted(loadAll)

async function loadAll() {
  loading.value = true
  try {
    await Promise.all([loadQuestions(), loadSets()])
  } finally {
    loading.value = false
  }
}

async function loadQuestions() {
  const params = new URLSearchParams()
  if (keyword.value.trim()) params.set('keyword', keyword.value.trim())
  if (typeFilter.value) params.set('type', typeFilter.value)
  if (statusFilter.value) params.set('status', statusFilter.value)
  questions.value = await apiGet(`/api/admin/question-bank/questions?${params.toString()}`)
}

async function loadSets() {
  sets.value = await apiGet('/api/admin/question-bank/sets')
}

function openQuestionCreate() {
  editingQuestionId.value = null
  Object.assign(questionForm, {
    questionCode: '', courseId: props.courses[0]?.id, chapterId: props.courses[0]?.chapters?.[0]?.id,
    questionType: 'SINGLE', stem: '', optionValues: { A: '', B: '', C: '', D: '' },
    correctAnswer: '', explanation: '', difficulty: 1, experience: 10,
    knowledgePoints: '', status: 'DRAFT'
  })
  questionModal.value = true
}

function openQuestionEdit(record: any) {
  editingQuestionId.value = record.id
  const options = Object.fromEntries((record.options || []).map((option: any) => [option.key, option.label]))
  Object.assign(questionForm, {
    ...record,
    optionValues: { A: options.A || '', B: options.B || '', C: options.C || '', D: options.D || '' }
  })
  questionModal.value = true
}

async function saveQuestion() {
  saving.value = true
  try {
    const payload = {
      ...questionForm,
      options: optionKeys
        .filter((key) => questionForm.optionValues[key]?.trim())
        .map((key) => ({ key, label: questionForm.optionValues[key].trim() }))
    }
    if (editingQuestionId.value) await apiPut(`/api/admin/question-bank/questions/${editingQuestionId.value}`, payload)
    else await apiPost('/api/admin/question-bank/questions', payload)
    message.success('题目已保存')
    questionModal.value = false
    await loadAll()
  } catch (error: any) {
    message.error(error?.message || '题目保存失败')
  } finally {
    saving.value = false
  }
}

async function removeQuestion(id: number) {
  await apiDelete(`/api/admin/question-bank/questions/${id}`)
  message.success('题目已物理删除')
  await loadAll()
}

function openSetCreate() {
  editingSetId.value = null
  Object.assign(setForm, {
    setCode: '', title: '', courseId: props.courses[0]?.id,
    chapterId: props.courses[0]?.chapters?.[0]?.id, mode: 'ORDERED',
    drawCount: 0, passScore: 60, status: 'DRAFT', sortOrder: 0, questionIds: []
  })
  setModal.value = true
}

async function openSetEdit(id: number) {
  const record: any = await apiGet(`/api/admin/question-bank/sets/${id}`)
  editingSetId.value = id
  Object.assign(setForm, record)
  setModal.value = true
}

async function saveSet() {
  saving.value = true
  try {
    if (editingSetId.value) await apiPut(`/api/admin/question-bank/sets/${editingSetId.value}`, setForm)
    else await apiPost('/api/admin/question-bank/sets', setForm)
    message.success(setForm.status === 'PUBLISHED' ? '题组已保存并发布' : '题组草稿已保存')
    setModal.value = false
    await loadAll()
  } catch (error: any) {
    message.error(error?.message || '题组保存失败')
  } finally {
    saving.value = false
  }
}

async function removeSet(id: number) {
  await apiDelete(`/api/admin/question-bank/sets/${id}`)
  message.success('题组和课程入口已物理删除')
  await loadAll()
}

async function previewImport(file: File) {
  const data = new FormData()
  data.append('file', file)
  overwrite.value = false
  try {
    importPreview.value = await apiUpload('/api/admin/question-bank/imports/preview', data)
    message[importPreview.value.valid ? 'success' : 'warning'](importPreview.value.valid ? '文件校验通过' : '请修正导入错误')
  } catch (error: any) {
    message.error(error?.message || '文件解析失败')
  }
  return false
}

async function commitImport() {
  committing.value = true
  try {
    const result: any = await apiPost(
      `/api/admin/question-bank/imports/${importPreview.value.batchId}/commit`,
      { overwrite: overwrite.value }
    )
    message.success(`已导入 ${result.questionCount} 道题目和 ${result.questionSetCount} 个题组草稿`)
    importPreview.value = null
    activeTab.value = 'sets'
    await loadAll()
  } catch (error: any) {
    message.error(error?.message || '导入提交失败')
  } finally {
    committing.value = false
  }
}

async function downloadTemplate() {
  const blob = await apiDownload('/api/admin/question-bank/imports/template')
  const url = URL.createObjectURL(blob)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = 'question-bank-template.xlsx'
  anchor.click()
  URL.revokeObjectURL(url)
}

function chaptersFor(courseId: number) {
  const course = props.courses.find((item) => item.id === courseId)
  return (course?.chapters || []).map((chapter: any) => ({ label: chapter.title, value: chapter.id }))
}

function typeName(type: string) {
  return typeOptions.find((item) => item.value === type)?.label || type
}

function statusName(status: string) {
  return statusOptions.find((item) => item.value === status)?.label || status
}

function answerPlaceholder(type: string) {
  return ({ SINGLE: 'A', MULTIPLE: 'A|C', TRUE_FALSE: 'TRUE 或 FALSE', FILL_BLANK: '同义答案用 |，多空用 ;;' } as any)[type]
}

function filterQuestionOption(input: string, option: any) {
  return String(option.label || '').toLowerCase().includes(input.toLowerCase())
}
</script>

<style scoped>
.admin-content-page { display: grid; gap: 18px; }
.admin-page-head { display: flex; align-items: center; justify-content: space-between; gap: 20px; }
.admin-page-head h1 { margin: 0; font-size: 24px; }
.admin-page-head p { margin: 4px 0 0; color: #64748b; }
.filter-row { display: grid; grid-template-columns: minmax(260px, 1fr) 160px 160px; gap: 10px; margin-bottom: 14px; }
.tab-actions { display: flex; justify-content: flex-end; margin-bottom: 14px; }
.import-layout { display: grid; grid-template-columns: minmax(320px, .8fr) minmax(440px, 1.2fr); gap: 22px; }
.import-report { display: grid; align-content: start; gap: 14px; }
.commit-row { display: flex; justify-content: space-between; align-items: center; gap: 16px; }
.form-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 0 16px; }
.form-grid.three { grid-template-columns: repeat(3, 1fr); }
.option-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 0 16px; }
@media (max-width: 900px) {
  .admin-page-head, .commit-row { align-items: stretch; flex-direction: column; }
  .filter-row, .import-layout, .form-grid, .form-grid.three, .option-grid { grid-template-columns: 1fr; }
}
</style>
