<template>
  <!--
    The browser does NOT build the file. It only:
      1. POSTs to start the export (gets a jobId back instantly),
      2. polls status,
      3. shows a download link once the server says ready.
  -->
  <div class="export-panel">
    <label>Field delimiter</label>
    <select v-model="delimiter" :disabled="busy">
      <option value="comma">Comma ( , ) — .csv</option>
      <option value="pipe">Pipe ( | ) — .txt</option>
      <option value="tab">Tab — .tsv</option>
    </select>

    <button :disabled="busy" @click="startExport">
      {{ busy ? 'Preparing…' : 'Export catalog to Excel' }}
    </button>

    <p v-if="status === 'RUNNING'" class="muted">
      Preparing your file on the server… {{ rowsWritten.toLocaleString() }} rows so far.
    </p>

    <p v-if="status === 'FAILED'" class="error">
      Export failed: {{ error }}
    </p>

    <a
      v-if="status === 'DONE'"
      :href="downloadUrl"
      class="download-link"
      download
    >
      ⬇ Download catalog_export.csv ({{ rowsWritten.toLocaleString() }} rows)
    </a>
  </div>
</template>

<script setup>
import { ref, computed, onUnmounted } from 'vue'

// Apache proxies /api/* to the Java backend (see apache config).
const API = '/api/export'

const jobId = ref(null)
const status = ref(null)      // PENDING | RUNNING | DONE | FAILED
const rowsWritten = ref(0)
const error = ref(null)
const delimiter = ref('comma') // comma | pipe | tab
let pollTimer = null

const busy = computed(() => status.value === 'PENDING' || status.value === 'RUNNING')
const downloadUrl = computed(() => jobId.value ? `${API}/${jobId.value}/file` : '#')

async function startExport() {
  resetState()
  status.value = 'PENDING'
  try {
    const res = await fetch(`${API}?delimiter=${delimiter.value}`, { method: 'POST' })
    if (!res.ok) throw new Error(`Start failed (HTTP ${res.status})`)
    const data = await res.json()
    jobId.value = data.jobId
    status.value = 'RUNNING'
    pollTimer = setInterval(poll, 2000)   // poll every 2s
  } catch (e) {
    status.value = 'FAILED'
    error.value = e.message
  }
}

async function poll() {
  if (!jobId.value) return
  try {
    const res = await fetch(`${API}/${jobId.value}/status`)
    if (!res.ok) throw new Error(`Status failed (HTTP ${res.status})`)
    const data = await res.json()
    status.value = data.status
    rowsWritten.value = data.rowsWritten ?? 0
    if (data.status === 'DONE' || data.status === 'FAILED') {
      stopPolling()
      if (data.status === 'FAILED') error.value = data.error
    }
  } catch (e) {
    stopPolling()
    status.value = 'FAILED'
    error.value = e.message
  }
}

function stopPolling() {
  if (pollTimer) { clearInterval(pollTimer); pollTimer = null }
}

function resetState() {
  stopPolling()
  jobId.value = null
  rowsWritten.value = 0
  error.value = null
}

onUnmounted(stopPolling)
</script>

<style scoped>
.export-panel { display: flex; flex-direction: column; gap: .5rem; align-items: flex-start; }
.muted { color: #666; }
.error { color: #c0392b; }
.download-link { font-weight: 600; }
</style>
