<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { fetchSystemStatus, type SystemStatus } from './api/system'
import {
  createKnowledgeBase,
  deleteDocument,
  deleteKnowledgeBase,
  listDocuments,
  listKnowledgeBases,
  retryDocument,
  uploadDocument,
  type DocumentStatus,
  type KnowledgeBase,
  type KnowledgeDocument,
} from './api/knowledge'
import {
  cancelAnswer,
  createChatSession,
  deleteChatSession,
  getChatSession,
  listChatSessions,
  streamQuestion,
  type ChatMessage,
  type ChatSessionSummary,
  type ChatStreamEvent,
  type StreamMetrics,
} from './api/chat'
import { renderSafeMarkdown } from './safeMarkdown'
import {
  createAgentTask, getAgentDownload, getReportSchema, listAgentTasks, retryAgentTask,
  type AgentTask,
} from './api/agent'

const systemStatus = ref<SystemStatus | null>(null)
const knowledgeBases = ref<KnowledgeBase[]>([])
const selectedKnowledgeBaseId = ref('')
const documents = ref<KnowledgeDocument[]>([])
const loadingKnowledgeBases = ref(false)
const loadingDocuments = ref(false)
const uploading = ref(false)
const createDialogVisible = ref(false)
const formName = ref('地质灾害知识库')
const formDescription = ref('用于存放规范、预案和巡检资料')
const fileInput = ref<HTMLInputElement | null>(null)
const activeView = ref<'documents' | 'chat' | 'agent'>('documents')
const reportSchema = ref<Record<string, any> | null>(null)
const agentTasks = ref<AgentTask[]>([])
const loadingAgent = ref(false)
const submittingAgent = ref(false)
const reportForm = ref<Record<string, any>>({
  platformName: '', inspectionDate: new Date().toISOString().slice(0, 10), inspector: '', summary: '', issues: [],
})
let agentPollingTimer: number | undefined
const chatSessions = ref<ChatSessionSummary[]>([])
const selectedSessionId = ref('')
const chatMessages = ref<ChatMessage[]>([])
const question = ref('')
const loadingSessions = ref(false)
const loadingChat = ref(false)
const asking = ref(false)
const chatError = ref('')
const streamStage = ref('')
const currentAssistantId = ref('')
const pendingUserId = ref('')
const pendingAssistantId = ref('')
const streamMetrics = ref<Record<string, StreamMetrics>>({})
let pollingTimer: number | undefined
let listController: AbortController | null = null
let sessionController: AbortController | null = null
let streamController: AbortController | null = null

const selectedKnowledgeBase = computed(() =>
  knowledgeBases.value.find((item) => item.id === selectedKnowledgeBaseId.value),
)

const hasProcessingDocuments = computed(() =>
  documents.value.some((item) => item.status === 'PENDING' || item.status === 'PROCESSING'),
)

async function loadSystemStatus() {
  try {
    systemStatus.value = await fetchSystemStatus()
  } catch {
    systemStatus.value = null
  }
}

async function loadKnowledgeBases() {
  loadingKnowledgeBases.value = true
  try {
    knowledgeBases.value = await listKnowledgeBases()
    if (!knowledgeBases.value.some((item) => item.id === selectedKnowledgeBaseId.value)) {
      selectedKnowledgeBaseId.value = knowledgeBases.value[0]?.id || ''
    }
  } catch (reason) {
    ElMessage.error(errorMessage(reason))
  } finally {
    loadingKnowledgeBases.value = false
  }
}

async function loadDocuments(silent = false) {
  if (!selectedKnowledgeBaseId.value) {
    documents.value = []
    return
  }
  listController?.abort()
  listController = new AbortController()
  if (!silent) loadingDocuments.value = true
  try {
    documents.value = await listDocuments(selectedKnowledgeBaseId.value, listController.signal)
  } catch (reason) {
    if (reason instanceof DOMException && reason.name === 'AbortError') return
    if (!silent) ElMessage.error(errorMessage(reason))
  } finally {
    if (!silent) loadingDocuments.value = false
  }
}

async function loadAgentWorkspace(silent = false) {
  if (!silent) loadingAgent.value = true
  try {
    const [schema, tasks] = await Promise.all([reportSchema.value ? Promise.resolve(reportSchema.value) : getReportSchema(), listAgentTasks()])
    reportSchema.value = schema
    agentTasks.value = tasks
  } catch (reason) {
    if (!silent) ElMessage.error(errorMessage(reason))
  } finally { if (!silent) loadingAgent.value = false }
}

function addInspectionIssue() {
  reportForm.value.issues.push({ title: '', severity: 'MEDIUM', description: '', recommendation: '' })
}

function removeInspectionIssue(index: string | number) { reportForm.value.issues.splice(Number(index), 1) }

async function submitReportTask() {
  if (!selectedKnowledgeBaseId.value || submittingAgent.value) return
  submittingAgent.value = true
  try {
    await createAgentTask(selectedKnowledgeBaseId.value, reportForm.value)
    await loadAgentWorkspace(true)
    ElMessage.success('巡检报告任务已创建，可离开页面等待后台完成')
  } catch (reason) { ElMessage.error(errorMessage(reason)) }
  finally { submittingAgent.value = false }
}

async function retryReportTask(task: AgentTask) {
  try { await retryAgentTask(task.id); await loadAgentWorkspace(true); ElMessage.success('已按原参数创建重试任务') }
  catch (reason) { ElMessage.error(errorMessage(reason)) }
}

async function downloadReport(task: AgentTask) {
  try {
    const download = await getAgentDownload(task.id)
    window.open(download.url, '_blank', 'noopener,noreferrer')
  } catch (reason) { ElMessage.error(errorMessage(reason)) }
}

function agentStatusLabel(task: AgentTask) {
  return { PENDING: '等待执行', EXECUTING: '执行中', DONE: '已完成', FAILED: '失败' }[task.status]
}

function agentStatusType(task: AgentTask) {
  return task.status === 'DONE' ? 'success' : task.status === 'FAILED' ? 'danger' : task.status === 'EXECUTING' ? 'warning' : 'info'
}

async function loadChatSessions() {
  sessionController?.abort()
  if (!selectedKnowledgeBaseId.value) {
    chatSessions.value = []
    selectedSessionId.value = ''
    chatMessages.value = []
    return
  }
  sessionController = new AbortController()
  loadingSessions.value = true
  chatError.value = ''
  try {
    chatSessions.value = await listChatSessions(selectedKnowledgeBaseId.value, sessionController.signal)
    const remembered = localStorage.getItem(sessionStorageKey(selectedKnowledgeBaseId.value)) || ''
    const nextSessionId = chatSessions.value.some((item) => item.id === remembered)
      ? remembered
      : chatSessions.value[0]?.id || ''
    selectedSessionId.value = nextSessionId
    if (nextSessionId) await loadChatSession(nextSessionId)
    else chatMessages.value = []
  } catch (reason) {
    if (reason instanceof DOMException && reason.name === 'AbortError') return
    chatError.value = errorMessage(reason)
  } finally {
    loadingSessions.value = false
  }
}

async function loadChatSession(sessionId = selectedSessionId.value) {
  if (!sessionId) {
    chatMessages.value = []
    return
  }
  loadingChat.value = true
  chatError.value = ''
  try {
    const session = await getChatSession(sessionId)
    if (session.id !== selectedSessionId.value) return
    chatMessages.value = session.messages || []
    streamMetrics.value = Object.fromEntries(
      chatMessages.value.filter((message) => message.metrics).map((message) => [message.id, message.metrics as StreamMetrics]),
    )
    localStorage.setItem(sessionStorageKey(session.knowledgeBaseId), session.id)
  } catch (reason) {
    chatError.value = errorMessage(reason)
  } finally {
    loadingChat.value = false
  }
}

async function startChatSession() {
  if (!selectedKnowledgeBaseId.value) return ''
  chatError.value = ''
  try {
    const session = await createChatSession(selectedKnowledgeBaseId.value)
    chatSessions.value = [session, ...chatSessions.value.filter((item) => item.id !== session.id)]
    selectedSessionId.value = session.id
    chatMessages.value = session.messages || []
    localStorage.setItem(sessionStorageKey(selectedKnowledgeBaseId.value), session.id)
    return session.id
  } catch (reason) {
    chatError.value = errorMessage(reason)
    return ''
  }
}

async function submitQuestion() {
  const prompt = question.value.trim()
  if (!prompt || asking.value) return
  asking.value = true
  chatError.value = ''
  try {
    const sessionId = selectedSessionId.value || (await startChatSession())
    if (!sessionId) return
    question.value = ''
    const clientRequestId = crypto.randomUUID()
    pendingUserId.value = `pending-user-${clientRequestId}`
    pendingAssistantId.value = `pending-assistant-${clientRequestId}`
    chatMessages.value.push(
      { id: pendingUserId.value, role: 'USER', content: prompt, status: 'COMPLETED', citations: [], createdAt: new Date().toISOString() },
      { id: pendingAssistantId.value, role: 'ASSISTANT', content: '', status: 'PENDING', citations: [], createdAt: new Date().toISOString() },
    )
    streamController = new AbortController()
    await streamQuestion(sessionId, prompt, {
      signal: streamController.signal,
      clientRequestId,
      onEvent: handleStreamEvent,
    })
    await Promise.all([loadChatSession(sessionId), refreshSessionSummaries()])
  } catch (reason) {
    if (!(reason instanceof DOMException && reason.name === 'AbortError')) {
      chatError.value = errorMessage(reason)
      question.value = prompt
    }
  } finally {
    asking.value = false
    streamStage.value = ''
    streamController = null
  }
}

function handleStreamEvent(event: ChatStreamEvent) {
  const data = event.data
  if (data.assistantMessageId) currentAssistantId.value = data.assistantMessageId
  if (event.type === 'start') {
    const pendingUser = chatMessages.value.find((item) => item.id === pendingUserId.value)
    if (pendingUser && data.userMessageId) pendingUser.id = data.userMessageId
    const pendingAssistant = chatMessages.value.find((item) => item.id === pendingAssistantId.value)
    if (pendingAssistant && data.assistantMessageId) pendingAssistant.id = data.assistantMessageId
    pendingUserId.value = ''
    pendingAssistantId.value = ''
    if (data.userMessage && !chatMessages.value.some((item) => item.id === data.userMessage?.id)) {
      chatMessages.value.push(data.userMessage)
    }
    if (data.assistantMessage) upsertMessage(data.assistantMessage)
    else if (data.assistantMessageId && !chatMessages.value.some((item) => item.id === data.assistantMessageId)) {
      chatMessages.value.push({
        id: data.assistantMessageId,
        role: 'ASSISTANT',
        content: '',
        status: 'PENDING',
        refused: false,
        citations: [],
        createdAt: data.timestamp || new Date().toISOString(),
      })
    }
    streamStage.value = '问题已接收'
  } else if (event.type === 'status') {
    streamStage.value = data.status === 'RETRIEVING' ? '正在检索资料' : '正在生成回答'
    updateAssistant(data.assistantMessageId, (message) => ({ ...message, status: data.status as ChatMessage['status'] }))
  } else if (event.type === 'delta') {
    streamStage.value = '正在生成回答'
    updateAssistant(data.assistantMessageId, (message) => ({
      ...message,
      status: 'GENERATING',
      content: message.content + (data.delta || ''),
    }))
  } else if (event.type === 'citations') {
    updateAssistant(data.assistantMessageId, (message) => ({ ...message, citations: data.citations || [] }))
  } else if (event.type === 'done') {
    updateAssistant(data.assistantMessageId, (message) => ({
      ...message,
      status: 'COMPLETED',
      refused: data.refused ?? message.refused,
      citations: data.citations || message.citations,
    }))
    if (data.assistantMessageId && data.metrics) streamMetrics.value[data.assistantMessageId] = data.metrics
    streamStage.value = '回答完成'
  } else if (event.type === 'cancelled') {
    updateAssistant(data.assistantMessageId, (message) => ({ ...message, status: 'CANCELLED' }))
    streamStage.value = '已停止生成'
  } else if (event.type === 'error') {
    updateAssistant(data.assistantMessageId, (message) => ({ ...message, status: 'FAILED' }))
    chatError.value = data.errorMessage || data.message || '回答生成失败'
  }
}

function updateAssistant(id: string | undefined, transform: (message: ChatMessage) => ChatMessage) {
  if (!id) return
  const index = chatMessages.value.findIndex((item) => item.id === id)
  if (index >= 0) chatMessages.value[index] = transform(chatMessages.value[index])
}

function upsertMessage(message: ChatMessage) {
  const index = chatMessages.value.findIndex((item) => item.id === message.id)
  if (index < 0) chatMessages.value.push(message)
  else chatMessages.value[index] = message
}

async function stopGeneration() {
  const assistantId = currentAssistantId.value
  streamController?.abort()
  if (!assistantId) return
  try {
    const result = await cancelAnswer(assistantId)
    updateAssistant(assistantId, (message) => ({ ...message, status: result.status }))
    streamStage.value = result.cancelled ? '已停止生成' : '回答已结束'
  } catch (reason) {
    chatError.value = errorMessage(reason)
  }
}

async function refreshSessionSummaries() {
  if (!selectedKnowledgeBaseId.value) return
  chatSessions.value = await listChatSessions(selectedKnowledgeBaseId.value)
}

async function removeSession(session: ChatSessionSummary) {
  try {
    await ElMessageBox.confirm(`确认删除会话“${session.title || '新对话'}”？`, '删除会话', {
      type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消',
    })
    if (session.id === selectedSessionId.value && asking.value) await stopGeneration()
    await deleteChatSession(session.id)
    if (localStorage.getItem(sessionStorageKey(selectedKnowledgeBaseId.value)) === session.id) {
      localStorage.removeItem(sessionStorageKey(selectedKnowledgeBaseId.value))
    }
    await loadChatSessions()
    ElMessage.success('会话已删除')
  } catch (reason) {
    if (reason === 'cancel' || reason === 'close') return
    ElMessage.error(errorMessage(reason))
  }
}

function messageStatusLabel(message: ChatMessage) {
  return {
    PENDING: '等待中', RETRIEVING: '检索中', GENERATING: '生成中', COMPLETED: '已完成',
    FAILED: '失败', CANCELLED: '已停止',
  }[message.status]
}

function formatMetrics(messageId: string) {
  const metrics = streamMetrics.value[messageId]
  if (!metrics) return ''
  const first = metrics.firstTokenDurationMs == null ? '—' : `${metrics.firstTokenDurationMs}ms`
  return `Token ${metrics.totalTokens}（输入 ${metrics.promptTokens} / 输出 ${metrics.completionTokens}） · 首 Token ${first} · 总耗时 ${metrics.totalDurationMs}ms · 尝试 ${metrics.modelAttempts} 次`
}

function chooseSession(sessionId: string) {
  streamController?.abort()
  selectedSessionId.value = sessionId
  localStorage.setItem(sessionStorageKey(selectedKnowledgeBaseId.value), sessionId)
  void loadChatSession(sessionId)
}

function sessionStorageKey(knowledgeBaseId: string) {
  return `kbagent:selected-session:${knowledgeBaseId}`
}

function scoreLabel(score: number) {
  return Number.isFinite(score) ? score.toFixed(3) : '—'
}

async function submitKnowledgeBase() {
  if (!formName.value.trim()) {
    ElMessage.warning('请输入知识库名称')
    return
  }
  try {
    const created = await createKnowledgeBase(formName.value.trim(), formDescription.value.trim())
    createDialogVisible.value = false
    await loadKnowledgeBases()
    selectedKnowledgeBaseId.value = created.id
    ElMessage.success('知识库已创建')
  } catch (reason) {
    ElMessage.error(errorMessage(reason))
  }
}

async function removeKnowledgeBase() {
  const knowledgeBase = selectedKnowledgeBase.value
  if (!knowledgeBase) return
  try {
    await ElMessageBox.confirm(`确认删除知识库“${knowledgeBase.name}”？`, '删除知识库', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
    await deleteKnowledgeBase(knowledgeBase.id)
    await loadKnowledgeBases()
    ElMessage.success('知识库已删除')
  } catch (reason) {
    if (reason === 'cancel' || reason === 'close') return
    ElMessage.error(errorMessage(reason))
  }
}

function chooseFile() {
  fileInput.value?.click()
}

async function handleFile(event: Event) {
  const target = event.target as HTMLInputElement
  const file = target.files?.[0]
  target.value = ''
  if (!file || !selectedKnowledgeBaseId.value) return
  uploading.value = true
  try {
    await uploadDocument(selectedKnowledgeBaseId.value, file)
    await loadDocuments(true)
    ElMessage.success('文档已上传，正在异步入库')
  } catch (reason) {
    ElMessage.error(errorMessage(reason))
  } finally {
    uploading.value = false
  }
}

async function retry(item: KnowledgeDocument) {
  try {
    await retryDocument(item.id)
    await loadDocuments(true)
    ElMessage.success('已重新提交处理任务')
  } catch (reason) {
    ElMessage.error(errorMessage(reason))
  }
}

async function removeDocument(item: KnowledgeDocument) {
  try {
    await ElMessageBox.confirm(`确认删除“${item.fileName}”及其向量数据？`, '删除文档', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
    await deleteDocument(item.id)
    await loadDocuments(true)
    ElMessage.success('文档已清理')
  } catch (reason) {
    if (reason === 'cancel' || reason === 'close') return
    ElMessage.error(errorMessage(reason))
  }
}

function statusLabel(status: DocumentStatus) {
  return {
    PENDING: '等待处理',
    PROCESSING: '处理中',
    COMPLETED: '已入库',
    FAILED: '处理失败',
    DELETING: '删除中',
    DELETE_FAILED: '删除失败',
  }[status]
}

function statusType(status: DocumentStatus) {
  if (status === 'COMPLETED') return 'success'
  if (status === 'FAILED' || status === 'DELETE_FAILED') return 'danger'
  if (status === 'PROCESSING') return 'warning'
  return 'info'
}

function formatBytes(bytes: number) {
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / 1024 / 1024).toFixed(1)} MB`
}

function errorMessage(reason: unknown) {
  return reason instanceof Error ? reason.message : '操作失败，请稍后重试'
}

watch(selectedKnowledgeBaseId, () => {
  void loadDocuments()
  void loadChatSessions()
})
watch(activeView, (view) => { if (view === 'agent') void loadAgentWorkspace() })
watch(() => agentTasks.value.some((task) => task.status === 'PENDING' || task.status === 'EXECUTING'), (active) => {
  if (active && agentPollingTimer === undefined) agentPollingTimer = window.setInterval(() => loadAgentWorkspace(true), 2000)
  else if (!active && agentPollingTimer !== undefined) { window.clearInterval(agentPollingTimer); agentPollingTimer = undefined }
})
watch(hasProcessingDocuments, (active) => {
  if (active && pollingTimer === undefined) {
    pollingTimer = window.setInterval(() => loadDocuments(true), 2000)
  } else if (!active && pollingTimer !== undefined) {
    window.clearInterval(pollingTimer)
    pollingTimer = undefined
  }
})

onMounted(async () => {
  await Promise.all([loadSystemStatus(), loadKnowledgeBases()])
})

onBeforeUnmount(() => {
  listController?.abort()
  sessionController?.abort()
  streamController?.abort()
  if (pollingTimer !== undefined) window.clearInterval(pollingTimer)
  if (agentPollingTimer !== undefined) window.clearInterval(agentPollingTimer)
})
</script>

<template>
  <div class="app-shell">
    <header class="topbar">
      <div class="brand-block">
        <div class="brand-mark">KB</div>
        <div>
          <strong>kbAgent</strong>
          <span>地质灾害知识智能体</span>
        </div>
      </div>
      <div class="runtime-pill" :class="{ offline: systemStatus?.status !== 'UP' }">
        <i />
        {{ systemStatus?.status === 'UP' ? `API ${systemStatus.version}` : 'API 未连接' }}
      </div>
    </header>

    <main class="workspace">
      <aside class="sidebar">
        <div class="sidebar-heading">
          <div>
            <span class="section-label">KNOWLEDGE BASE</span>
            <h2>知识库</h2>
          </div>
          <el-button circle type="primary" aria-label="创建知识库" @click="createDialogVisible = true">+</el-button>
        </div>

        <el-skeleton v-if="loadingKnowledgeBases" :rows="3" animated />
        <div v-else-if="knowledgeBases.length" class="knowledge-list">
          <button
            v-for="item in knowledgeBases"
            :key="item.id"
            class="knowledge-item"
            :class="{ active: item.id === selectedKnowledgeBaseId }"
            @click="selectedKnowledgeBaseId = item.id"
          >
            <span class="folder-icon">文</span>
            <span>
              <strong>{{ item.name }}</strong>
              <small>{{ item.description || '暂无描述' }}</small>
            </span>
          </button>
        </div>
        <el-empty v-else description="还没有知识库" :image-size="72" />
      </aside>

      <section class="main-panel">
        <template v-if="selectedKnowledgeBase">
          <div class="panel-heading">
            <div>
              <p class="eyebrow">KNOWLEDGE ASSISTANT · v0.6.0 DEV</p>
              <h1>{{ selectedKnowledgeBase.name }}</h1>
              <p>{{ selectedKnowledgeBase.description || '上传 PDF 或 DOCX，系统会自动解析、切块并生成向量。' }}</p>
            </div>
            <div class="panel-actions">
              <input ref="fileInput" type="file" accept=".pdf,.docx" hidden @change="handleFile" />
              <el-button plain type="danger" @click="removeKnowledgeBase">删除知识库</el-button>
              <el-button type="primary" :loading="uploading" @click="chooseFile">上传文档</el-button>
            </div>
          </div>

          <el-tabs v-model="activeView" class="workspace-tabs">
            <el-tab-pane label="文档管理" name="documents" />
            <el-tab-pane label="知识问答" name="chat" />
            <el-tab-pane label="巡检报告 Agent" name="agent" />
          </el-tabs>

          <template v-if="activeView === 'documents'">
          <div class="stats-row">
            <div><span>文档总数</span><strong>{{ documents.length }}</strong></div>
            <div><span>已入库</span><strong>{{ documents.filter((item) => item.status === 'COMPLETED').length }}</strong></div>
            <div><span>切块数量</span><strong>{{ documents.reduce((sum, item) => sum + item.chunkCount, 0) }}</strong></div>
          </div>

          <el-card class="document-card" shadow="never" v-loading="loadingDocuments">
            <template #header>
              <div class="document-card-heading">
                <div>
                  <span class="section-label">DOCUMENTS</span>
                  <h2>入库文档</h2>
                </div>
                <el-button text @click="loadDocuments()">刷新</el-button>
              </div>
            </template>

            <div v-if="documents.length" class="document-list">
              <article v-for="item in documents" :key="item.id" class="document-row">
                <div class="file-badge">{{ item.fileName.toLowerCase().endsWith('.pdf') ? 'PDF' : 'DOCX' }}</div>
                <div class="file-info">
                  <div class="file-title-row">
                    <strong>{{ item.fileName }}</strong>
                    <el-tag :type="statusType(item.status)" size="small" effect="light">
                      {{ statusLabel(item.status) }}
                    </el-tag>
                  </div>
                  <p>{{ formatBytes(item.fileSize) }} · 处理版本 {{ item.processingVersion }} · {{ item.chunkCount }} 个切块</p>
                  <el-progress
                    v-if="item.status === 'PENDING' || item.status === 'PROCESSING'"
                    :percentage="item.progress"
                    :stroke-width="6"
                  />
                  <el-alert
                    v-if="item.errorMessage"
                    :title="item.errorMessage"
                    type="error"
                    :closable="false"
                    show-icon
                  />
                </div>
                <div class="row-actions">
                  <el-button v-if="item.status === 'FAILED'" text type="primary" @click="retry(item)">重试</el-button>
                  <el-button text type="danger" @click="removeDocument(item)">删除</el-button>
                </div>
              </article>
            </div>
            <el-empty v-else description="上传第一份 PDF 或 DOCX 开始入库" />
          </el-card>
          </template>

          <section v-else-if="activeView === 'chat'" class="chat-workspace">
            <aside class="session-panel" v-loading="loadingSessions">
              <div class="session-heading">
                <div>
                  <span class="section-label">SESSIONS</span>
                  <h2>对话历史</h2>
                </div>
                <el-button size="small" type="primary" @click="startChatSession">新对话</el-button>
              </div>
              <div
                v-for="session in chatSessions"
                :key="session.id"
                class="session-item"
                :class="{ active: session.id === selectedSessionId }"
                role="button"
                tabindex="0"
                @click="chooseSession(session.id)"
                @keydown.enter="chooseSession(session.id)"
              >
                <span><strong>{{ session.title || '新对话' }}</strong><small>{{ new Date(session.updatedAt).toLocaleString() }}</small></span>
                <el-button text type="danger" size="small" aria-label="删除会话" @click.stop="removeSession(session)">×</el-button>
              </div>
              <el-empty v-if="!loadingSessions && !chatSessions.length" description="暂无对话" :image-size="52" />
            </aside>

            <div class="conversation-panel">
              <el-alert v-if="chatError" :title="chatError" type="error" show-icon :closable="false" />
              <div class="message-list" v-loading="loadingChat">
                <template v-if="chatMessages.length">
                  <article v-for="message in chatMessages" :key="message.id" class="message" :class="message.role.toLowerCase()">
                    <div class="message-role">{{ message.role === 'USER' ? '你' : 'kbAgent' }}</div>
                    <div class="message-body">
                      <el-alert
                        v-if="message.role === 'ASSISTANT' && message.refused"
                        title="现有资料不足以回答该问题"
                        type="warning"
                        :closable="false"
                        show-icon
                      />
                      <div class="message-meta">
                        <el-tag size="small" effect="plain">{{ messageStatusLabel(message) }}</el-tag>
                        <span v-if="formatMetrics(message.id)">{{ formatMetrics(message.id) }}</span>
                      </div>
                      <div class="markdown-body" v-html="renderSafeMarkdown(message.content)" />
                      <div v-if="message.citations?.length" class="citation-list">
                        <details v-for="citation in message.citations" :key="`${message.id}-${citation.chunkId}`" class="citation-card">
                          <summary>
                            <strong>{{ citation.fileName }}</strong>
                            <span>第 {{ citation.pageNumber ?? '—' }} 页 · chunk {{ citation.chunkIndex }} · {{ scoreLabel(citation.score) }}</span>
                          </summary>
                          <p>{{ citation.quote }}</p>
                        </details>
                      </div>
                    </div>
                  </article>
                </template>
                <div v-else class="chat-empty">
                  <span>问</span>
                  <h2>向知识库提问</h2>
                  <p>答案会标注文件、页码、切块及相关度；资料不足时不会推测。</p>
                </div>
              </div>
              <div class="question-box">
                <el-input
                  v-model="question"
                  type="textarea"
                  :rows="3"
                  maxlength="2000"
                  resize="none"
                  placeholder="输入关于当前知识库的问题，Ctrl/⌘ + Enter 发送"
                  @keydown.ctrl.enter.prevent="submitQuestion"
                  @keydown.meta.enter.prevent="submitQuestion"
                />
                <div>
                  <small>{{ streamStage || `基于 ${selectedKnowledgeBase.name} 检索` }}</small>
                  <el-button v-if="asking" type="danger" plain @click="stopGeneration">停止生成</el-button>
                  <el-button v-else type="primary" :disabled="!question.trim()" @click="submitQuestion">发送问题</el-button>
                </div>
              </div>
            </div>
          </section>

          <section v-else class="agent-workspace" v-loading="loadingAgent">
            <el-card shadow="never" class="agent-form-card">
              <template #header><div><span class="section-label">FIXED AGENT</span><h2>{{ reportSchema?.title || '平台巡检报告' }}</h2></div></template>
              <el-alert title="当前为匿名浏览器会话隔离，不代表账号级认证；完整登录权限将在 v0.7 提供。" type="info" :closable="false" show-icon />
              <el-form label-position="top" class="report-form">
                <el-form-item :label="reportSchema?.properties?.platformName?.title || '平台名称'" required><el-input v-model="reportForm.platformName" maxlength="120" /></el-form-item>
                <el-form-item :label="reportSchema?.properties?.inspectionDate?.title || '巡检日期'" required><el-date-picker v-model="reportForm.inspectionDate" value-format="YYYY-MM-DD" type="date" /></el-form-item>
                <el-form-item :label="reportSchema?.properties?.inspector?.title || '巡检人'" required><el-input v-model="reportForm.inspector" maxlength="100" /></el-form-item>
                <el-form-item :label="reportSchema?.properties?.summary?.title || '总体情况'" required><el-input v-model="reportForm.summary" type="textarea" :rows="4" maxlength="4000" show-word-limit /></el-form-item>
                <div class="issue-heading"><strong>{{ reportSchema?.properties?.issues?.title || '问题清单' }}</strong><el-button size="small" @click="addInspectionIssue">添加问题</el-button></div>
                <div v-for="(issue, index) in reportForm.issues" :key="index" class="issue-editor">
                  <el-input v-model="issue.title" placeholder="问题标题" maxlength="200" />
                  <el-select v-model="issue.severity"><el-option label="低风险" value="LOW" /><el-option label="中风险" value="MEDIUM" /><el-option label="高风险" value="HIGH" /></el-select>
                  <el-input v-model="issue.description" type="textarea" placeholder="问题描述" maxlength="2000" />
                  <el-input v-model="issue.recommendation" type="textarea" placeholder="处置建议" maxlength="2000" />
                  <el-button text type="danger" @click="removeInspectionIssue(index)">删除</el-button>
                </div>
                <el-button type="primary" :loading="submittingAgent" :disabled="!reportForm.platformName || !reportForm.inspector || !reportForm.summary" @click="submitReportTask">异步生成 DOCX</el-button>
              </el-form>
            </el-card>
            <el-card shadow="never" class="agent-task-card">
              <template #header><div class="document-card-heading"><div><span class="section-label">TASKS</span><h2>报告任务</h2></div><el-button text @click="loadAgentWorkspace()">刷新</el-button></div></template>
              <article v-for="task in agentTasks" :key="task.id" class="agent-task-row">
                <div><strong>{{ String(task.input.platformName || '平台巡检报告') }}</strong><small>{{ new Date(task.createdAt).toLocaleString() }} · {{ task.stage }}</small></div>
                <el-tag :type="agentStatusType(task)">{{ agentStatusLabel(task) }}</el-tag>
                <el-progress :percentage="task.progress" :status="task.status === 'FAILED' ? 'exception' : task.status === 'DONE' ? 'success' : undefined" />
                <el-alert v-if="task.errorMessage" :title="task.errorMessage" type="error" :closable="false" />
                <div><el-button v-if="task.status === 'FAILED'" text type="primary" @click="retryReportTask(task)">按原参数重试</el-button><el-button v-if="task.status === 'DONE'" type="primary" size="small" @click="downloadReport(task)">下载 DOCX</el-button></div>
              </article>
              <el-empty v-if="!agentTasks.length" description="还没有报告任务" />
            </el-card>
          </section>
        </template>

        <div v-else class="empty-workspace">
          <span class="empty-symbol">KB</span>
          <h1>创建第一个知识库</h1>
          <p>知识库用于组织地灾规范、应急预案和巡检资料。</p>
          <el-button type="primary" size="large" @click="createDialogVisible = true">创建知识库</el-button>
        </div>
      </section>
    </main>

    <el-dialog v-model="createDialogVisible" title="创建知识库" width="min(480px, 92vw)">
      <el-form label-position="top">
        <el-form-item label="名称" required>
          <el-input v-model="formName" maxlength="120" show-word-limit />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="formDescription" type="textarea" :rows="3" maxlength="1000" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createDialogVisible = false">取消</el-button>
        <el-button type="primary" @click="submitKnowledgeBase">创建</el-button>
      </template>
    </el-dialog>
  </div>
</template>
