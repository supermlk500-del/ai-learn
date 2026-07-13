<template>
  <div>
    <h1>用户管理</h1>
    <a-alert message="管理员可查看学生学习详情；经验和等级由资源完成事件自动计算，不提供手动改分入口。" type="info" show-icon />
    <a-table :data-source="users" row-key="phone" class="mt16" :pagination="false">
      <a-table-column title="昵称" data-index="nickname" />
      <a-table-column title="手机号" data-index="phone" />
      <a-table-column title="学校" data-index="school" />
      <a-table-column title="等级" data-index="level" />
      <a-table-column title="经验" data-index="experience" />
      <a-table-column title="已完成资源" data-index="completedResources" />
      <a-table-column title="AI 调用" data-index="aiCalls" />
      <a-table-column title="最近学习课程" data-index="lastCourse" />
      <a-table-column title="操作">
        <template #default="{ record }"><a-button @click="openDetail(record)">查看学习详情</a-button></template>
      </a-table-column>
    </a-table>

    <a-modal v-model:open="detailOpen" title="学生学习详情" :footer="null" width="980px">
      <a-spin :spinning="detailLoading">
        <template v-if="detail">
          <a-descriptions bordered size="small" :column="2">
            <a-descriptions-item label="昵称">{{ detail.user.nickname }}</a-descriptions-item>
            <a-descriptions-item label="手机号">{{ detail.user.phone }}</a-descriptions-item>
            <a-descriptions-item label="学校">{{ detail.user.school }}</a-descriptions-item>
            <a-descriptions-item label="学院/社团">{{ detail.user.college }}</a-descriptions-item>
            <a-descriptions-item label="等级">{{ detail.user.level }} {{ detail.user.levelName }}</a-descriptions-item>
            <a-descriptions-item label="累计经验">{{ detail.user.experience }}</a-descriptions-item>
          </a-descriptions>

          <div class="mini-stat-grid mt16">
            <div><span>完成资源</span><b>{{ detail.stats.completedResources }}</b></div>
            <div><span>答题次数</span><b>{{ detail.stats.questionAttempts }}</b></div>
            <div><span>答对次数</span><b>{{ detail.stats.correctAnswers }}</b></div>
            <div><span>游戏次数</span><b>{{ detail.stats.gameAttempts }}</b></div>
            <div><span>AI 调用</span><b>{{ detail.stats.aiCalls }}</b></div>
          </div>

          <a-tabs class="mt16">
            <a-tab-pane key="courses" tab="课程进度">
              <a-table :data-source="detail.courseProgress" row-key="id" size="small" :pagination="false">
                <a-table-column title="课程" data-index="title" />
                <a-table-column title="分类" data-index="categoryName" />
                <a-table-column title="资源完成">
                  <template #default="{ record }">{{ record.completedResources }} / {{ record.totalResources }}</template>
                </a-table-column>
                <a-table-column title="进度">
                  <template #default="{ record }"><a-progress :percent="record.progress" /></template>
                </a-table-column>
              </a-table>
            </a-tab-pane>

            <a-tab-pane key="recent" tab="最近完成">
              <a-list :data-source="detail.recentCompleted">
                <template #renderItem="{ item }">
                  <a-list-item>{{ item.courseTitle }} / {{ item.title }} · {{ item.type }} · +{{ item.experience }} 经验 · {{ item.completedAt }}</a-list-item>
                </template>
              </a-list>
            </a-tab-pane>

            <a-tab-pane key="logs" tab="经验流水">
              <a-timeline>
                <a-timeline-item v-for="(log, index) in detail.experienceLogs" :key="index">
                  {{ log.description }} · +{{ log.amount }} · {{ log.createdAt }}
                </a-timeline-item>
              </a-timeline>
            </a-tab-pane>

            <a-tab-pane key="questions" tab="答题记录">
              <a-table :data-source="detail.questionAttempts" size="small" :pagination="false">
                <a-table-column title="题目" data-index="title" />
                <a-table-column title="提交" data-index="submittedAnswer" />
                <a-table-column title="正确答案" data-index="correctAnswer" />
                <a-table-column title="结果">
                  <template #default="{ record }"><a-tag :color="record.correct ? 'green' : 'red'">{{ record.correct ? '正确' : '错误' }}</a-tag></template>
                </a-table-column>
                <a-table-column title="时间" data-index="createdAt" />
              </a-table>
            </a-tab-pane>

            <a-tab-pane key="games" tab="游戏成绩">
              <a-table :data-source="detail.gameAttempts" size="small" :pagination="false">
                <a-table-column title="游戏" data-index="title" />
                <a-table-column title="得分" data-index="score" />
                <a-table-column title="用时(秒)" data-index="durationSeconds" />
                <a-table-column title="时间" data-index="createdAt" />
              </a-table>
            </a-tab-pane>
          </a-tabs>
        </template>
      </a-spin>
    </a-modal>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { apiGet } from '../api'

defineProps<{ users: any[] }>()

const detailOpen = ref(false)
const detailLoading = ref(false)
const detail = ref<any>(null)

async function openDetail(user: any) {
  detailOpen.value = true
  detailLoading.value = true
  try {
    detail.value = await apiGet(`/api/admin/users/${user.id}/learning-detail`)
  } finally {
    detailLoading.value = false
  }
}
</script>
