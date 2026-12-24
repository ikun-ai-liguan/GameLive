<template>
  <div class="settings">
    <el-card>
      <template #header>
        <div class="card-head">
          <span>服务器与播放器设置</span>
          <el-tag type="info" size="small">无需重新打包</el-tag>
        </div>
      </template>

      <el-alert
        type="info"
        :closable="false"
        show-icon
        title="手机 App 里 localhost 指的是手机本身。先点「一键自动发现电脑」，或手动把 localhost 改成电脑的局域网 IP，手机与电脑需在同一 Wi-Fi。"
        class="tip"
      />

      <el-form :model="form" label-position="top" class="form">
        <el-form-item label="API 地址（后端 /api）">
          <el-input v-model="form.apiBaseUrl" placeholder="http://192.168.1.100:8080/api" />
        </el-form-item>
        <el-form-item label="WebSocket 地址（弹幕）">
          <el-input v-model="form.wsBaseUrl" placeholder="ws://192.168.1.100:8080" />
        </el-form-item>
        <el-form-item label="FLV 拉流前缀">
          <el-input v-model="form.flvPrefix" placeholder="http://192.168.1.100:8081/live/" />
        </el-form-item>
        <el-form-item label="RTMP 推流前缀（主播 OBS 用）">
          <el-input v-model="form.rtmpPrefix" placeholder="rtmp://192.168.1.100:1935/live/" />
        </el-form-item>
      </el-form>

      <div class="actions">
        <el-button type="success" :loading="scanning" @click="autoDiscover">一键自动发现电脑</el-button>
        <el-button type="primary" :loading="testing" @click="testConnection">测试连接</el-button>
        <el-button @click="save">保存设置</el-button>
        <el-button text @click="reset">恢复默认</el-button>
      </div>
      <div v-if="testResult" class="test-result" :class="{ ok: testOk }">{{ testResult }}</div>

      <el-divider />
      <div class="about">
        <h3>关于 GameLive</h3>
        <p>版本 1.2.0 · Vue 3 + SpringBoot + MySQL · 支持直播观看、弹幕、礼物、点赞、关注、历史、榜单与后台管理。</p>
        <p>端口说明：后端 8080、HTTP-FLV 8081、RTMP 1935。首次使用请先在后端初始化数据库。</p>
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import axios from 'axios'
import {
  serverConfig,
  getCurrentConfig,
  saveServerConfig,
  resetServerConfig
} from '@/config'

const form = reactive({
  apiBaseUrl: '',
  wsBaseUrl: '',
  flvPrefix: '',
  rtmpPrefix: ''
})

const testing = ref(false)
const scanning = ref(false)
const testResult = ref('')
const testOk = ref(false)

/** 通过 WebRTC 候选地址获取手机在局域网中的 IP */
const getLocalIp = () => new Promise((resolve) => {
  try {
    const pc = new RTCPeerConnection({ iceServers: [] })
    let done = false
    const finish = (ip) => {
      if (done) return
      done = true
      try { pc.close() } catch (e) { /* ignore */ }
      resolve(ip)
    }
    pc.createDataChannel('')
    pc.onicecandidate = (event) => {
      if (!event.candidate) return
      const match = event.candidate.candidate.match(/(\d+\.\d+\.\d+\.\d+)/)
      if (match && !match[1].startsWith('127.')) finish(match[1])
    }
    pc.createOffer().then((offer) => pc.setLocalDescription(offer)).catch(() => finish(''))
    setTimeout(() => finish(''), 1500)
  } catch (error) {
    resolve('')
  }
})

/** 在同一 WiFi 下自动扫描运行着 GameLive 后端的电脑 */
const autoDiscover = async () => {
  scanning.value = true
  testResult.value = '正在扫描同一 WiFi 下的电脑…'
  testOk.value = false
  try {
    const ip = await getLocalIp()
    const subnet = ip ? ip.split('.').slice(0, 3).join('.') : '192.168.0'
    const candidates = []
    for (let i = 1; i <= 254; i++) candidates.push(`${subnet}.${i}`)
    // 优先探测常见路由器分配段
    candidates.sort((a, b) => Number(b.split('.')[3]) - Number(a.split('.')[3]))

    let found = ''
    for (let i = 0; i < candidates.length && !found; i += 24) {
      const batch = candidates.slice(i, i + 24)
      const results = await Promise.all(batch.map(async (host) => {
        try {
          const res = await axios.get(`http://${host}:8080/api/categories`, { timeout: 900 })
          return res.status >= 200 && res.status < 300 ? host : ''
        } catch (error) {
          return ''
        }
      }))
      found = results.find(Boolean) || ''
    }
    if (found) {
      form.apiBaseUrl = `http://${found}:8080/api`
      form.wsBaseUrl = `ws://${found}:8080`
      form.flvPrefix = `http://${found}:8081/live/`
      form.rtmpPrefix = `rtmp://${found}:1935/live/`
      saveServerConfig({ ...form })
      testOk.value = true
      testResult.value = `已找到电脑 ${found}，地址已自动填入并保存 ✓`
      ElMessage.success('已自动连接电脑')
    } else {
      testResult.value = `未在 ${subnet}.x 网段发现后端，请确认电脑已启动「启动演示.bat」且手机与电脑连同一 WiFi`
    }
  } finally {
    scanning.value = false
  }
}

const syncForm = () => {
  const current = getCurrentConfig()
  Object.keys(form).forEach((key) => {
    form[key] = current[key]
  })
}

const save = () => {
  const empty = Object.keys(form).find((key) => !form[key]?.trim())
  if (empty) {
    ElMessage.warning('请填写完整的服务器地址')
    return
  }
  Object.keys(form).forEach((key) => {
    form[key] = form[key].trim()
  })
  saveServerConfig({ ...form })
  ElMessage.success('设置已保存，立即生效')
}

const reset = () => {
  resetServerConfig()
  syncForm()
  testResult.value = ''
  ElMessage.success('已恢复默认设置')
}

const testConnection = async () => {
  const api = String(form.apiBaseUrl || '').trim().replace(/\/$/, '')
  if (!api) {
    ElMessage.warning('请先填写 API 地址')
    return
  }
  testing.value = true
  testResult.value = ''
  try {
    const response = await axios.get(`${api}/categories`, { timeout: 8000 })
    const ok = response.status >= 200 && response.status < 300
    testOk.value = ok
    testResult.value = ok ? '连接成功：后端可访问 ✓' : `连接异常：HTTP ${response.status}`
  } catch (error) {
    testOk.value = false
    testResult.value = `连接失败：${error.message || '无法访问后端'}（请检查 IP、端口与防火墙）`
  } finally {
    testing.value = false
  }
}

onMounted(syncForm)
</script>

<style scoped>
.settings { max-width: 760px; margin: 0 auto; }
.card-head { display: flex; align-items: center; gap: 8px; }
.tip { margin-bottom: 18px; }
.form { margin-top: 8px; }
.actions { display: flex; gap: 10px; flex-wrap: wrap; }
.test-result { margin-top: 12px; padding: 10px 12px; border-radius: 6px; background: #fef0f0; color: #c45656; font-size: 13px; }
.test-result.ok { background: #f0f9eb; color: #529b2e; }
.about h3 { margin: 0 0 8px; font-size: 15px; }
.about p { margin: 4px 0; color: #606266; font-size: 13px; line-height: 1.6; }
</style>
