<template>
  <div class="ai-layout">
    <a-card class="sessions">
      <template #title>
        <div class="flex-title">
          <span>AI 会话</span>
          <a-button size="small" type="primary" @click="$emit('new-conversation')">新建</a-button>
        </div>
      </template>
      <div
        v-for="conversation in conversations"
        :key="conversation.id"
        class="session"
        :class="{ active: conversation.id === activeConversationId }"
        @click="$emit('select-conversation', conversation.id)"
      >
        <span>{{ conversation.title }}</span>
        <a-button
          type="text"
          danger
          size="small"
          title="删除会话"
          @click.stop="$emit('delete-conversation', conversation.id)"
        >
          <DeleteOutlined />
        </a-button>
      </div>
    </a-card>
    <a-card class="chat-card">
      <template #title>
        <span>Kimi/Moonshot AI 助手</span>
        <a-tag color="green">自由聊天 · 调用日志入库</a-tag>
      </template>
      <div class="messages">
        <div v-for="(msg, index) in messages" :key="index" class="message" :class="msg.role === 'USER' ? 'user' : 'assistant'">
          {{ msg.content }}
        </div>
      </div>
      <div class="chat-input">
        <a-input v-model:value="input" placeholder="问 AI：卷积神经网络如何识别图像？" @press-enter="send" />
        <a-button type="primary" @click="send">发送</a-button>
      </div>
    </a-card>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { DeleteOutlined } from '@ant-design/icons-vue'
defineProps<{ messages: any[]; conversations: any[]; activeConversationId: number | null }>()
const emit = defineEmits(['send', 'new-conversation', 'select-conversation', 'delete-conversation'])
const input = ref('')
function send() {
  if (!input.value.trim()) return
  emit('send', input.value)
  input.value = ''
}
</script>
