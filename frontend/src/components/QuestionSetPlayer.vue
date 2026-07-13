<template>
  <div class="question-player">
    <div v-if="loading" class="question-loading"><a-spin tip="正在准备题组..." /></div>
    <a-result
      v-else-if="errorText"
      status="warning"
      title="题组暂时无法开始"
      :sub-title="errorText"
    >
      <template #extra><a-button @click="startSession">重新加载</a-button></template>
    </a-result>
    <template v-else-if="session && currentQuestion">
      <div class="question-toolbar">
        <div>
          <a-tag>{{ typeLabel(currentQuestion.questionType) }}</a-tag>
          <span>第 {{ currentIndex + 1 }} / {{ session.totalCount }} 题</span>
        </div>
        <a-progress :percent="progressPercent" :show-info="false" size="small" />
      </div>

      <article class="question-body">
        <h3>{{ currentQuestion.stem }}</h3>

        <a-radio-group
          v-if="currentQuestion.questionType === 'SINGLE'"
          v-model:value="singleAnswer"
          class="answer-list"
          :disabled="Boolean(currentResult)"
        >
          <a-radio v-for="option in currentQuestion.options" :key="option.key" :value="option.key">
            <b>{{ option.key }}.</b> {{ option.label }}
          </a-radio>
        </a-radio-group>

        <a-checkbox-group
          v-else-if="currentQuestion.questionType === 'MULTIPLE'"
          v-model:value="multipleAnswer"
          class="answer-list"
          :disabled="Boolean(currentResult)"
        >
          <a-checkbox v-for="option in currentQuestion.options" :key="option.key" :value="option.key">
            <b>{{ option.key }}.</b> {{ option.label }}
          </a-checkbox>
        </a-checkbox-group>

        <a-radio-group
          v-else-if="currentQuestion.questionType === 'TRUE_FALSE'"
          v-model:value="singleAnswer"
          class="answer-list"
          :disabled="Boolean(currentResult)"
        >
          <a-radio value="TRUE">正确</a-radio>
          <a-radio value="FALSE">错误</a-radio>
        </a-radio-group>

        <div v-else class="blank-list">
          <a-input
            v-for="(_, index) in blankAnswers"
            :key="index"
            v-model:value="blankAnswers[index]"
            :disabled="Boolean(currentResult)"
            :placeholder="`填写第 ${index + 1} 个空`"
          />
        </div>
      </article>

      <a-alert
        v-if="currentResult"
        class="answer-feedback"
        :type="currentResult.correct ? 'success' : 'warning'"
        show-icon
        :message="currentResult.correct ? `回答正确，获得 ${currentResult.experienceGained || 0} 经验` : '回答错误，不扣经验'"
      >
        <template #description>
          <p><b>正确答案：</b>{{ displayAnswer(currentResult.correctAnswer) }}</p>
          <p><b>基础解析：</b>{{ currentResult.explanation || '请结合课程正文复盘本题。' }}</p>
          <p v-if="currentResult.aiExplanation"><b>AI 解析：</b>{{ currentResult.aiExplanation }}</p>
          <p v-else-if="authenticated && aiLoading">正在生成 AI 解析...</p>
          <p v-else-if="!authenticated">登录后可保存经验并获得答后 AI 解析。</p>
        </template>
      </a-alert>

      <div class="question-actions">
        <span>答错不扣经验，每道题首次答对只奖励一次。</span>
        <a-space>
          <a-button v-if="currentIndex > 0" @click="goPrevious">上一题</a-button>
          <a-button
            v-if="!currentResult"
            type="primary"
            :disabled="!canSubmit"
            :loading="submitting"
            @click="submitAnswer"
          >提交答案</a-button>
          <a-button v-else-if="currentIndex < session.questions.length - 1" type="primary" @click="goNext">下一题</a-button>
          <a-button v-else type="primary" @click="showSummary = true">查看结果</a-button>
        </a-space>
      </div>
    </template>

    <a-result
      v-else-if="session"
      :status="session.passed ? 'success' : 'info'"
      :title="session.passed ? '本次练习已通过' : '本次练习已完成'"
      :sub-title="`答对 ${session.correctCount} / ${session.totalCount} 题`"
    >
      <template #extra><a-button type="primary" @click="startSession">再练一次</a-button></template>
    </a-result>

    <a-modal v-model:open="showSummary" title="练习结果" :footer="null">
      <a-result
        :status="session?.passed ? 'success' : 'info'"
        :title="session?.passed ? '达到本题组通过标准' : '已完成作答，可以继续巩固'"
        :sub-title="`本次答对 ${session?.correctCount || 0} / ${session?.totalCount || 0} 题`"
      >
        <template #extra>
          <a-button @click="showSummary = false">查看错题</a-button>
          <a-button type="primary" @click="startSession">重新练习</a-button>
        </template>
      </a-result>
    </a-modal>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { message } from 'ant-design-vue'
import { apiGet, apiPost } from '../api'

const props = defineProps<{ resource: any; authenticated: boolean }>()
const emit = defineEmits(['progress-updated'])
const loading = ref(false)
const submitting = ref(false)
const aiLoading = ref(false)
const errorText = ref('')
const session = ref<any>(null)
const currentIndex = ref(0)
const singleAnswer = ref('')
const multipleAnswer = ref<string[]>([])
const blankAnswers = ref<string[]>([''])
const results = reactive<Record<number, any>>({})
const showSummary = ref(false)

const currentQuestion = computed(() => session.value?.questions?.[currentIndex.value] || null)
const currentResult = computed(() => currentQuestion.value ? results[currentQuestion.value.id] : null)
const progressPercent = computed(() => Math.round(((session.value?.answeredCount || 0) * 100) / Math.max(1, session.value?.totalCount || 1)))
const canSubmit = computed(() => {
  if (!currentQuestion.value) return false
  if (currentQuestion.value.questionType === 'MULTIPLE') return multipleAnswer.value.length > 0
  if (currentQuestion.value.questionType === 'FILL_BLANK') return blankAnswers.value.every((value) => value.trim())
  return Boolean(singleAnswer.value)
})

watch(currentQuestion, resetAnswer, { immediate: true })

onMounted(startSession)

async function startSession() {
  loading.value = true
  errorText.value = ''
  showSummary.value = false
  currentIndex.value = 0
  Object.keys(results).forEach((key) => delete results[Number(key)])
  try {
    session.value = await apiPost('/api/learning/question-sessions', { resourceId: props.resource.id })
    hydrateResults()
  } catch (error: any) {
    errorText.value = error?.message || '题组加载失败'
  } finally {
    loading.value = false
  }
}

async function submitAnswer() {
  if (!currentQuestion.value || !canSubmit.value || submitting.value) return
  submitting.value = true
  const questionId = currentQuestion.value.id
  try {
    const answer = encodedAnswer()
    const result: any = await apiPost(
      `/api/learning/question-sessions/${session.value.id}/questions/${questionId}/submit`,
      { answer }
    )
    results[questionId] = result
    session.value = await apiGet(`/api/learning/question-sessions/${session.value.id}`)
    hydrateResults()
    message[result.correct ? 'success' : 'warning'](result.correct ? '回答正确' : '回答错误，不扣经验')
    if (props.authenticated) await loadAiExplanation(questionId)
    if (result.sessionCompleted) {
      showSummary.value = true
      emit('progress-updated', result)
    }
  } catch (error: any) {
    message.error(error?.message || '答案提交失败')
  } finally {
    submitting.value = false
  }
}

async function loadAiExplanation(questionId: number) {
  aiLoading.value = true
  try {
    const data: any = await apiPost(
      `/api/learning/question-sessions/${session.value.id}/questions/${questionId}/ai-explanation`
    )
    results[questionId] = { ...results[questionId], aiExplanation: data.explanation || data.content }
  } catch {
    results[questionId] = { ...results[questionId], aiExplanation: 'AI 解析暂时不可用，基础解析仍可正常查看。' }
  } finally {
    aiLoading.value = false
  }
}

function hydrateResults() {
  for (const question of session.value?.questions || []) {
    if (question.answered) {
      results[question.id] = {
        ...results[question.id],
        correct: question.correct,
        correctAnswer: question.correctAnswer,
        explanation: question.explanation,
        experienceGained: results[question.id]?.experienceGained || 0
      }
    }
  }
}

function resetAnswer() {
  const question = currentQuestion.value
  singleAnswer.value = question?.submittedAnswer || ''
  multipleAnswer.value = question?.submittedAnswer ? question.submittedAnswer.split('|') : []
  const count = Math.max(1, question?.blankCount || 1)
  blankAnswers.value = question?.submittedAnswer
    ? question.submittedAnswer.split(';;')
    : Array.from({ length: count }, () => '')
}

function encodedAnswer() {
  if (currentQuestion.value.questionType === 'MULTIPLE') return [...multipleAnswer.value].sort().join('|')
  if (currentQuestion.value.questionType === 'FILL_BLANK') return blankAnswers.value.map((value) => value.trim()).join(';;')
  return singleAnswer.value
}

function goNext() {
  currentIndex.value = Math.min(session.value.questions.length - 1, currentIndex.value + 1)
}

function goPrevious() {
  currentIndex.value = Math.max(0, currentIndex.value - 1)
}

function typeLabel(type: string) {
  return ({ SINGLE: '单选题', MULTIPLE: '多选题', TRUE_FALSE: '判断题', FILL_BLANK: '填空题' } as any)[type] || type
}

function displayAnswer(answer: string) {
  if (!answer) return ''
  return answer.replaceAll('|', '、').replaceAll(';;', '；')
}
</script>

<style scoped>
.question-player { min-height: 440px; }
.question-loading { min-height: 360px; display: grid; place-items: center; }
.question-toolbar { display: grid; grid-template-columns: auto 180px; gap: 18px; align-items: center; padding-bottom: 16px; border-bottom: 1px solid #e2e8f0; }
.question-toolbar > div { display: flex; align-items: center; gap: 10px; }
.question-body { padding: 24px 0; }
.question-body h3 { margin: 0 0 20px; font-size: 19px; line-height: 1.7; }
.answer-list { display: grid; gap: 12px; width: 100%; }
.answer-list :deep(.ant-radio-wrapper), .answer-list :deep(.ant-checkbox-wrapper) { margin: 0; padding: 12px 14px; border: 1px solid #e2e8f0; background: #fff; }
.blank-list { display: grid; gap: 10px; }
.answer-feedback { margin-top: 4px; }
.answer-feedback p { margin: 4px 0; white-space: pre-wrap; }
.question-actions { display: flex; justify-content: space-between; align-items: center; gap: 16px; padding-top: 18px; border-top: 1px solid #e2e8f0; color: #64748b; }
@media (max-width: 720px) {
  .question-toolbar { grid-template-columns: 1fr; }
  .question-actions { align-items: stretch; flex-direction: column; }
}
</style>
