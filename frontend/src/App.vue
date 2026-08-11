<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { fetchSystemStatus, type SystemStatus } from './api/system'

const status = ref<SystemStatus | null>(null)
const loading = ref(false)
const error = ref('')
let controller: AbortController | null = null

const statusType = computed(() => (status.value?.status === 'UP' ? 'success' : 'danger'))

async function refreshStatus() {
  controller?.abort()
  controller = new AbortController()
  loading.value = true
  error.value = ''
  try {
    status.value = await fetchSystemStatus(controller.signal)
  } catch (reason) {
    if (reason instanceof DOMException && reason.name === 'AbortError') return
    status.value = null
    error.value = reason instanceof Error ? reason.message : '无法连接后端服务'
    ElMessage.error(error.value)
  } finally {
    loading.value = false
  }
}

onMounted(refreshStatus)
onBeforeUnmount(() => controller?.abort())
</script>

<template>
  <div class="app-shell">
    <header class="topbar">
      <div class="brand-mark">KB</div>
      <div>
        <strong>kbAgent</strong>
        <span>地质灾害行业智能工作流平台</span>
      </div>
    </header>

    <main class="content">
      <section class="hero">
        <p class="eyebrow">DEMO FOUNDATION · v0.1.0</p>
        <h1>让专业知识检索与业务任务执行更可控</h1>
        <p class="lead">
          当前版本已建立前后端工程、统一接口规范与基础设施连接。后续版本将逐步加入知识入库、RAG 问答和平台巡检报告 Agent。
        </p>
      </section>

      <el-card class="status-card" shadow="never">
        <template #header>
          <div class="card-header">
            <div>
              <span class="section-label">运行状态</span>
              <h2>后端服务连通性</h2>
            </div>
            <el-button type="primary" :loading="loading" @click="refreshStatus">重新检测</el-button>
          </div>
        </template>

        <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
        <el-skeleton v-else-if="loading && !status" :rows="3" animated />
        <div v-else-if="status" class="status-grid">
          <div class="metric">
            <span>服务</span>
            <strong>{{ status.service }}</strong>
          </div>
          <div class="metric">
            <span>版本</span>
            <strong>{{ status.version }}</strong>
          </div>
          <div class="metric">
            <span>状态</span>
            <el-tag :type="statusType" effect="dark">{{ status.status }}</el-tag>
          </div>
          <div class="metric">
            <span>服务器时间</span>
            <strong>{{ new Date(status.serverTime).toLocaleString() }}</strong>
          </div>
        </div>
      </el-card>

      <section class="roadmap">
        <div class="section-heading">
          <span class="section-label">迭代路线</span>
          <h2>从工程骨架到可演示智能体</h2>
        </div>
        <div class="roadmap-grid">
          <article class="roadmap-item active">
            <span>01</span>
            <h3>工程基础</h3>
            <p>前后端、数据设施、迁移与 CI。</p>
          </article>
          <article class="roadmap-item">
            <span>02—04</span>
            <h3>知识问答</h3>
            <p>文档入库、RAG、引用和流式对话。</p>
          </article>
          <article class="roadmap-item">
            <span>05—06</span>
            <h3>Agent 与检索</h3>
            <p>巡检报告 Agent 与混合检索。</p>
          </article>
          <article class="roadmap-item">
            <span>07—09</span>
            <h3>发布准备</h3>
            <p>安全、测试、部署与 Demo 冻结。</p>
          </article>
        </div>
      </section>
    </main>
  </div>
</template>
