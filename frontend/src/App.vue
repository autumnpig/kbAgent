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
let pollingTimer: number | undefined
let listController: AbortController | null = null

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

watch(selectedKnowledgeBaseId, () => loadDocuments())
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
  if (pollingTimer !== undefined) window.clearInterval(pollingTimer)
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
              <p class="eyebrow">DOCUMENT INGESTION · v0.2.0</p>
              <h1>{{ selectedKnowledgeBase.name }}</h1>
              <p>{{ selectedKnowledgeBase.description || '上传 PDF 或 DOCX，系统会自动解析、切块并生成向量。' }}</p>
            </div>
            <div class="panel-actions">
              <input ref="fileInput" type="file" accept=".pdf,.docx" hidden @change="handleFile" />
              <el-button plain type="danger" @click="removeKnowledgeBase">删除知识库</el-button>
              <el-button type="primary" :loading="uploading" @click="chooseFile">上传文档</el-button>
            </div>
          </div>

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
