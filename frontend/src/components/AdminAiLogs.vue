<template>
  <div>
    <h1>AI 调用统计</h1>
    <p class="page-desc">记录学生自由聊天、模型、状态、耗时和 token 估算。未配置 KIMI_API_KEY 时状态会显示 FALLBACK。</p>
    <a-table :data-source="logs" :pagination="{ pageSize: 8 }" row-key="id">
      <a-table-column title="用户" data-index="user" />
      <a-table-column title="功能" data-index="feature" />
      <a-table-column title="模型" data-index="model" />
      <a-table-column title="状态" data-index="status">
        <template #default="{ record }">
          <a-tag :color="record.status === 'SUCCESS' ? 'green' : 'orange'">{{ record.status }}</a-tag>
        </template>
      </a-table-column>
      <a-table-column title="耗时(ms)" data-index="latencyMs" />
      <a-table-column title="Token" data-index="tokens" />
      <a-table-column title="请求摘要" data-index="requestPreview" />
      <a-table-column title="回复摘要" data-index="responsePreview" />
    </a-table>
  </div>
</template>

<script setup lang="ts">
defineProps<{ logs: any[] }>()
</script>
