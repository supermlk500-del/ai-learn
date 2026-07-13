<template>
  <div>
    <h1>排行榜</h1>
    <p class="page-desc">积分 = 累计经验，等级升级不消耗经验。</p>
    <a-table :data-source="ranking" :pagination="false" row-key="rank" :row-class-name="rowClass">
      <a-table-column title="排名" data-index="rank" />
      <a-table-column title="昵称" data-index="nickname" />
      <a-table-column title="等级" data-index="level" />
      <a-table-column title="累计经验" data-index="experience" />
      <a-table-column title="完成课程数" data-index="completedCourses" />
    </a-table>
  </div>
</template>

<script setup lang="ts">
const props = defineProps<{ ranking: any[]; currentUser: string }>()
const rowClass = (record: any) => record.nickname === props.currentUser ? 'current-row' : ''
</script>
