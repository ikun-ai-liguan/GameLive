<template>
  <div class="room" v-loading="loading">
    <el-row :gutter="16">
      <!-- 播放器区域 -->
      <el-col :xs="24" :lg="17">
        <el-card>
          <div class="source-bar">
            <span class="source-label">真实直播源</span>
            <el-button
              v-for="s in BILI_LIVE_SOURCES"
              :key="s.id"
              size="small"
              :type="playerMode === 'bili' && biliRoomId === String(s.roomId) ? 'primary' : 'default'"
              @click="selectBiliSource(s)"
            >{{ s.game }}</el-button>
            <el-button size="small" text @click="switchToOwn">自播 FLV / 演示</el-button>
          </div>
          <div class="player-wrap">
            <video v-show="!demoStage" ref="videoRef" class="player" controls autoplay playsinline muted></video>
            <canvas v-show="demoStage" ref="demoCanvasRef" class="demo-canvas"></canvas>
            <div v-if="demoStage" class="demo-badge">
              <span class="live-dot"></span> 演示画面 · 无需 OBS 推流
              <el-button size="small" text @click="reconnect">重连直播流</el-button>
            </div>
            <div v-if="!playing && !demoStage && !connecting" class="player-placeholder">
              <el-icon><VideoCamera /></el-icon>
              <span>点击「重连直播流」或切换上方真实直播源</span>
            </div>
          </div>
          <div class="source-note">
            <span v-if="playerMode === 'bili'">
              正在播放 B 站官方实时直播流（课程作业演示用，未转存内容）· 当前源：{{ activeSourceLabel }}
            </span>
            <span v-else>正在播放本项目自播 RTMP/HTTP-FLV 流（无推流时自动显示演示画面）</span>
            <el-button size="small" text type="primary" @click="reconnect">刷新直播源</el-button>
          </div>
          <div class="room-head">
            <h2>{{ room.title || '直播间' }}</h2>
            <div class="meta">
              在线 {{ room.viewerCount || 0 }} · 点赞 {{ room.likeCount || 0 }}
              <el-tag v-if="room.status === 'LIVING'" type="danger" size="small" class="ml">直播中</el-tag>
            </div>
          </div>
          <el-alert v-if="room.notice" :title="room.notice" type="info" :closable="false" show-icon />

          <div class="room-actions">
            <el-button :type="liked ? 'danger' : 'default'" @click="sendLike">
              <el-icon><GoodsFilled /></el-icon> {{ liked ? '已点赞' : '点赞' }}
            </el-button>
            <el-button @click="router.push('/ranking')"><el-icon><Trophy /></el-icon> 礼物榜</el-button>
            <el-button v-if="isLoggedIn && room.anchorId !== userStore.userId" @click="toggleFollow">
              {{ following ? '已关注' : '关注主播' }}
            </el-button>
            <el-button text type="danger" @click="openReport">举报</el-button>
          </div>
        </el-card>
      </el-col>

      <!-- 互动区域 -->
      <el-col :xs="24" :lg="7">
        <el-card class="interact">
          <template #header>
            <div class="interact-head">
              <span>弹幕互动</span>
              <el-tag size="small" :type="wsConnected ? 'success' : 'info'">
                {{ wsConnected ? '已连接' : '连接中' }}
              </el-tag>
            </div>
          </template>
          <div ref="danmuListRef" class="danmu-list">
            <div v-for="(d, i) in danmuList" :key="`${d.createTime || ''}-${i}`" class="danmu-item">
              <span class="danmu-user">{{ d.nickname || '观众' }}：</span>
              <span>{{ d.content }}</span>
            </div>
            <el-empty v-if="danmuList.length === 0" description="快来发第一条弹幕" :image-size="60" />
          </div>
          <div class="danmu-input">
            <el-input v-model="danmuInput" placeholder="发条弹幕…" maxlength="200" @keyup.enter="sendDanmu" />
            <el-button type="primary" @click="sendDanmu">发送</el-button>
          </div>

          <el-divider />
          <div class="actions">
            <el-select v-model="selectedGift" placeholder="选择礼物" style="width: 130px">
              <el-option v-for="g in gifts" :key="g.id" :label="`${g.name} ¥${g.price}`" :value="g.id" />
            </el-select>
            <el-button type="warning" :loading="giftSending" @click="sendGiftHandler">打赏</el-button>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <el-dialog v-model="reportVisible" title="举报此直播间" width="420px">
      <el-form label-position="top">
        <el-form-item label="举报原因">
          <el-input v-model="reportReason" type="textarea" :rows="3" placeholder="请描述违规内容" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="reportVisible = false">取消</el-button>
        <el-button type="danger" :loading="reporting" @click="submitReport">提交举报</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, onBeforeUnmount, ref, nextTick } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import flvjs from 'flv.js'
import { getRoom, listGifts, sendGift, listDanmu } from '@/api/live'
import { followAnchor, unfollowAnchor } from '@/api/user'
import {
  likeRoom,
  isRoomLiked,
  recordHistory,
  createReport
} from '@/api/interaction'
import { getApiBaseUrl, getFlvPrefix, getWsBaseUrl } from '@/config'
import { BILI_LIVE_SOURCES, parseBiliRoomId } from '@/config/liveSources'
import { useUserStore } from '@/stores/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const roomId = route.params.id
const isLoggedIn = computed(() => userStore.isLoggedIn)

const room = ref({})
const gifts = ref([])
const danmuList = ref([])
const danmuInput = ref('')
const selectedGift = ref(null)
const loading = ref(false)
const giftSending = ref(false)
const playing = ref(false)
const liked = ref(false)
const following = ref(false)
const wsConnected = ref(false)
const reportVisible = ref(false)
const reportReason = ref('')
const reporting = ref(false)

const videoRef = ref(null)
const danmuListRef = ref(null)
const demoCanvasRef = ref(null)
const demoStage = ref(false)
const playerMode = ref('bili')
const biliRoomId = ref('')
const connecting = ref(false)
const activeSourceLabel = computed(() => {
  const found = BILI_LIVE_SOURCES.find((s) => String(s.roomId) === String(biliRoomId.value))
  return found ? `${found.game} · ${found.anchor}` : `B站房间 ${biliRoomId.value}`
})

const selectBiliSource = (source) => {
  biliRoomId.value = String(source.roomId)
  playerMode.value = 'bili'
  playBiliStream(source.roomId)
}

const switchToOwn = () => {
  playerMode.value = 'own'
  setupPlayer()
}

const reconnect = () => {
  if (playerMode.value === 'bili' && biliRoomId.value) {
    playBiliStream(biliRoomId.value)
  } else {
    setupPlayer()
  }
}

/** 通过后端同源代理播放 B 站官方 HTTP-FLV 直播流（无跨域与防盗链问题） */
const playBiliStream = async (roomNo) => {
  stopDemoStage()
  destroyPlayer()
  playing.value = false
  demoStage.value = false
  connecting.value = true
  try {
    const url = `${String(getApiBaseUrl()).replace(/\/$/, '')}/live/bili-stream?roomId=${encodeURIComponent(roomNo)}`
    const video = videoRef.value
    if (!video || !flvjs.isSupported()) {
      startDemoStage()
      return
    }
    player = flvjs.createPlayer({ type: 'flv', url, isLive: true })
    video.addEventListener('canplay', onVideoCanPlay)
    video.addEventListener('playing', onVideoCanPlay)
    player.on(flvjs.Events.ERROR, fallbackToDemoStage)
    player.attachMediaElement(video)
    player.load()
    player.play().catch(() => {})
    demoTimer = setTimeout(fallbackToDemoStage, 12000)
  } catch (error) {
    startDemoStage()
  } finally {
    connecting.value = false
  }
}
let player = null
let ws = null
let reconnectTimer = null
let demoTimer = null
let demoRaf = null
let demoStart = 0
const onVideoCanPlay = () => {
  playing.value = true
  demoStage.value = false
  stopDemoStage()
}

const loadRoom = async () => {
  loading.value = true
  try {
    room.value = await getRoom(roomId) || {}
    await Promise.all([loadDanmuHistory(), loadLiked()])
    const externalId = parseBiliRoomId(room.value.streamKey)
    if (externalId) {
      biliRoomId.value = externalId
      playerMode.value = 'bili'
      await playBiliStream(externalId)
    } else {
      playerMode.value = 'own'
      setupPlayer()
    }
    if (isLoggedIn.value) {
      await recordHistory(roomId).catch(() => {})
    }
  } finally {
    loading.value = false
  }
}

const loadDanmuHistory = async () => {
  try {
    const history = await listDanmu(roomId)
    danmuList.value = Array.isArray(history) ? history : []
    await scrollToBottom()
  } catch (error) {
    danmuList.value = []
  }
}

const loadLiked = async () => {
  if (!isLoggedIn.value) return
  try {
    liked.value = Boolean(await isRoomLiked(roomId))
  } catch (error) {
    liked.value = false
  }
}

/** 停止演示画布动画 */
const stopDemoStage = () => {
  if (demoTimer) { clearTimeout(demoTimer); demoTimer = null }
  if (demoRaf) { cancelAnimationFrame(demoRaf); demoRaf = null }
}

/** 销毁真实流播放器 */
const destroyPlayer = () => {
  if (player) {
    try { player.destroy() } catch (e) { /* ignore */ }
    player = null
  }
  if (videoRef.value) videoRef.value.removeEventListener('canplay', onVideoCanPlay)
}

/** 无真实直播流时自动播放内置演示画面，保证作业演示始终有画面 */
const fallbackToDemoStage = () => {
  if (playing.value) return
  destroyPlayer()
  startDemoStage()
}

const startDemoStage = () => {
  stopDemoStage()
  demoStage.value = true
  demoStart = Date.now()
  nextTick(drawDemoFrame)
}

const drawDemoFrame = () => {
  const canvas = demoCanvasRef.value
  if (!canvas || !demoStage.value) return
  const dpr = Math.min(window.devicePixelRatio || 1, 2)
  const w = canvas.clientWidth || 640
  const h = canvas.clientHeight || 360
  const pw = Math.round(w * dpr)
  const ph = Math.round(h * dpr)
  if (canvas.width !== pw || canvas.height !== ph) {
    canvas.width = pw
    canvas.height = ph
  }
  const ctx = canvas.getContext('2d')
  if (!ctx) return
  const t = (Date.now() - demoStart) / 1000
  ctx.save()
  ctx.scale(dpr, dpr)

  // 深空渐变背景
  const bg = ctx.createLinearGradient(0, 0, w, h)
  bg.addColorStop(0, '#0b1026')
  bg.addColorStop(0.55, '#131a3a')
  bg.addColorStop(1, '#1b1033')
  ctx.fillStyle = bg
  ctx.fillRect(0, 0, w, h)

  // 霓虹地平线网格
  const horizon = h * 0.56
  ctx.strokeStyle = 'rgba(79, 172, 254, 0.22)'
  ctx.lineWidth = 1
  for (let i = 0; i < 9; i++) {
    const y = horizon + Math.pow(i / 8, 1.7) * (h - horizon)
    ctx.beginPath(); ctx.moveTo(0, y); ctx.lineTo(w, y); ctx.stroke()
  }
  for (let i = -8; i <= 8; i++) {
    ctx.beginPath()
    ctx.moveTo(w / 2 + i * 16, horizon)
    ctx.lineTo(w / 2 + i * (w / 8), h)
    ctx.stroke()
  }

  // 飘动光球
  for (let i = 0; i < 18; i++) {
    const x = ((i * 97 + t * (16 + (i % 5) * 9)) % (w + 60)) - 30
    const y = ((i * 53 + Math.sin(t * 0.8 + i) * 24) % horizon)
    const r = 2 + (i % 4)
    ctx.beginPath()
    ctx.arc(x, y, r, 0, Math.PI * 2)
    ctx.fillStyle = i % 3 === 0 ? 'rgba(255, 114, 169, 0.65)' : 'rgba(97, 218, 251, 0.55)'
    ctx.fill()
  }

  // 中央游戏风 HUD 卡片
  const cardW = Math.min(w * 0.62, 380)
  const cardH = Math.min(h * 0.34, 124)
  const cx = (w - cardW) / 2
  const cy = (h - cardH) / 2 - 12
  ctx.fillStyle = 'rgba(10, 16, 38, 0.72)'
  ctx.fillRect(cx, cy, cardW, cardH)
  ctx.strokeStyle = 'rgba(97, 218, 251, 0.55)'
  ctx.lineWidth = 1.5
  ctx.strokeRect(cx, cy, cardW, cardH)

  ctx.fillStyle = '#e6f4ff'
  ctx.font = `bold ${Math.max(16, Math.min(26, w * 0.04))}px "Microsoft YaHei", sans-serif`
  ctx.textAlign = 'center'
  ctx.fillText(room.value.title || 'GameLive 游戏直播', w / 2, cy + cardH * 0.36)

  ctx.fillStyle = '#8ecff8'
  ctx.font = `${Math.max(11, Math.min(14, w * 0.022))}px "Microsoft YaHei", sans-serif`
  ctx.fillText('演示模式 · 画面实时渲染中', w / 2, cy + cardH * 0.62)

  // 动态血条/能量条
  const barW = cardW * 0.72
  const barX = (w - barW) / 2
  const barY = cy + cardH * 0.78
  ctx.fillStyle = 'rgba(255,255,255,0.14)'
  ctx.fillRect(barX, barY, barW, 7)
  ctx.fillStyle = '#67e8a0'
  ctx.fillRect(barX, barY, barW * (0.55 + 0.4 * Math.abs(Math.sin(t * 0.7))), 7)

  // 左上角 LIVE 标识
  ctx.fillStyle = '#f43f5e'
  ctx.beginPath()
  if (ctx.roundRect) ctx.roundRect(16, 14, 66, 24, 5)
  else ctx.rect(16, 14, 66, 24)
  ctx.fill()
  ctx.fillStyle = '#fff'
  ctx.font = 'bold 13px sans-serif'
  ctx.textAlign = 'center'
  ctx.fillText('● LIVE', 49, 30)

  // 底部滚动弹幕
  const lines = danmuList.value.slice(-3).map((d) => `${d.nickname || '观众'}：${d.content}`)
  const fallbackLines = ['欢迎来到 GameLive 直播间！', '主播操作太秀了 666', '点赞关注不迷路～']
  const ticker = lines.length ? lines : fallbackLines
  ctx.fillStyle = 'rgba(0, 0, 0, 0.45)'
  ctx.fillRect(0, h - 36, w, 36)
  ctx.fillStyle = '#e2e8f0'
  ctx.font = '12px "Microsoft YaHei", sans-serif'
  ctx.textAlign = 'left'
  const text = ticker.join('    |    ')
  const offset = (t * 45) % Math.max(w + 400, text.length * 12 + w)
  ctx.fillText(text, w - offset, h - 13)
  ctx.fillText(text, w - offset + Math.max(w + 400, text.length * 12 + w), h - 13)

  ctx.restore()
  demoRaf = requestAnimationFrame(drawDemoFrame)
}

/** 优先播放 RTMP 对应的 HTTP-FLV 流；无流或连接失败时自动切到演示画面 */
const setupPlayer = () => {
  playerMode.value = 'own'
  stopDemoStage()
  destroyPlayer()
  const video = videoRef.value
  playing.value = false
  demoStage.value = false
  connecting.value = false

  const streamUrl = room.value.status === 'LIVING'
    ? `${String(getFlvPrefix()).replace(/\/$/, '')}/${room.value.streamKey || roomId}`
    : (room.value.replayUrl || '')
  if (!video || !flvjs.isSupported() || !streamUrl) {
    startDemoStage()
    return
  }

  try {
    player = flvjs.createPlayer({
      type: 'flv',
      url: streamUrl,
      isLive: room.value.status === 'LIVING'
    })
    video.addEventListener('canplay', onVideoCanPlay)
    player.on(flvjs.Events.ERROR, fallbackToDemoStage)
    player.attachMediaElement(video)
    player.load()
    player.play().catch(fallbackToDemoStage)
    demoTimer = setTimeout(fallbackToDemoStage, 1800)
  } catch (error) {
    fallbackToDemoStage()
  }
}

/** WebSocket 弹幕：地址为 wsBaseUrl + 后端 /ws/danmu/{roomId} */
const connectWs = () => {
  if (ws && ws.readyState === WebSocket.OPEN) return
  const base = String(getWsBaseUrl()).replace(/\/$/, '')
  const url = `${base}/ws/danmu/${roomId}`
  try {
    ws = new WebSocket(url)
    ws.onopen = () => { wsConnected.value = true }
    ws.onmessage = (event) => {
      try {
        const msg = JSON.parse(event.data)
        danmuList.value.push(msg)
        if (danmuList.value.length > 200) danmuList.value.shift()
        scrollToBottom()
      } catch (error) {
        // 忽略非法消息
      }
    }
    ws.onclose = () => {
      wsConnected.value = false
      if (!reconnectTimer) {
        reconnectTimer = setTimeout(() => {
          reconnectTimer = null
          connectWs()
        }, 5000)
      }
    }
    ws.onerror = () => {
      wsConnected.value = false
    }
  } catch (error) {
    wsConnected.value = false
  }
}

const sendDanmu = () => {
  const content = danmuInput.value.trim()
  if (!content) return
  if (!isLoggedIn.value) {
    ElMessage.warning('请先登录后再发送弹幕')
    return
  }
  if (ws && ws.readyState === WebSocket.OPEN) {
    ws.send(JSON.stringify({
      userId: userStore.userId,
      nickname: userStore.nickname || '观众',
      content
    }))
    danmuInput.value = ''
  } else {
    ElMessage.warning('弹幕连接尚未就绪，请稍后再试')
  }
}

const sendLike = async () => {
  if (!isLoggedIn.value) {
    ElMessage.warning('请先登录后再点赞')
    return
  }
  try {
    await likeRoom(roomId)
    liked.value = true
    room.value.likeCount = (room.value.likeCount || 0) + 1
    ElMessage.success('感谢点赞')
  } catch (error) {
    // 拦截器已提示
  }
}

const toggleFollow = async () => {
  if (!room.value.anchorId) {
    ElMessage.warning('暂无主播信息')
    return
  }
  try {
    if (following.value) {
      await unfollowAnchor(room.value.anchorId)
      following.value = false
      ElMessage.success('已取消关注')
    } else {
      await followAnchor(room.value.anchorId)
      following.value = true
      ElMessage.success('关注成功')
    }
  } catch (error) {
    // ignore
  }
}

const sendGiftHandler = async () => {
  if (!selectedGift.value) {
    ElMessage.warning('请先选择礼物')
    return
  }
  if (!isLoggedIn.value) {
    ElMessage.warning('请先登录后再打赏')
    return
  }
  giftSending.value = true
  try {
    await sendGift({ roomId: Number(roomId), giftId: selectedGift.value, giftCount: 1 })
    ElMessage.success('打赏成功')
    selectedGift.value = null
  } catch (error) {
    // ignore
  } finally {
    giftSending.value = false
  }
}

const openReport = () => {
  if (!isLoggedIn.value) {
    ElMessage.warning('请先登录后再举报')
    return
  }
  reportReason.value = ''
  reportVisible.value = true
}

const submitReport = async () => {
  if (!reportReason.value.trim()) {
    ElMessage.warning('请填写举报原因')
    return
  }
  reporting.value = true
  try {
    await createReport({ targetType: 'ROOM', targetId: Number(roomId), reason: reportReason.value.trim() })
    reportVisible.value = false
    ElMessage.success('举报已提交')
  } catch (error) {
    // ignore
  } finally {
    reporting.value = false
  }
}

const scrollToBottom = async () => {
  await nextTick()
  if (danmuListRef.value) {
    danmuListRef.value.scrollTop = danmuListRef.value.scrollHeight
  }
}

onMounted(() => {
  loadRoom()
  listGifts().then((res) => { gifts.value = res || [] }).catch(() => {})
  connectWs()
})

onBeforeUnmount(() => {
  stopDemoStage()
  if (reconnectTimer) clearTimeout(reconnectTimer)
  if (ws) ws.close()
  destroyPlayer()
})
</script>

<style scoped>
.source-bar { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; margin-bottom: 10px; }
.source-label { font-size: 13px; color: #606266; margin-right: 2px; }
.source-note { font-size: 12px; color: #909399; margin-top: 8px; }
.player-wrap {
  position: relative;
  background: #000;
  border-radius: 6px;
  min-height: 300px;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
}
.player { width: 100%; max-height: 480px; }
.demo-canvas { width: 100%; height: 340px; display: block; }
.demo-badge {
  position: absolute; top: 46px; left: 16px; display: flex; align-items: center; gap: 6px;
  background: rgba(10, 16, 38, 0.72); color: #dbeafe; font-size: 12px;
  padding: 4px 10px; border-radius: 5px; border: 1px solid rgba(97, 218, 251, 0.35);
}
.demo-badge .el-button { min-height: 24px; padding: 0 4px; color: #8ecff8; }
.live-dot { width: 7px; height: 7px; border-radius: 50%; background: #f43f5e; display: inline-block; }
.player-placeholder { display: flex; flex-direction: column; align-items: center; gap: 8px; color: #8a94a6; font-size: 13px; }
.player-placeholder .el-icon { font-size: 42px; }
.room-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin: 14px 0 10px; flex-wrap: wrap; }
.room-head h2 { margin: 0; font-size: 18px; }
.meta { color: #909399; font-size: 13px; }
.ml { margin-left: 8px; }
.room-actions { display: flex; gap: 8px; flex-wrap: wrap; margin-top: 14px; }
.interact-head { display: flex; align-items: center; justify-content: space-between; }
.danmu-list { height: 260px; overflow-y: auto; margin-bottom: 12px; }
.danmu-item { line-height: 1.8; font-size: 14px; }
.danmu-user { color: #409eff; }
.danmu-input { display: flex; gap: 8px; }
.actions { display: flex; gap: 8px; flex-wrap: wrap; }
@media (max-width: 768px) {
  .player-wrap { min-height: 210px; }
  .demo-canvas { height: 210px; }
  .danmu-list { height: 220px; }
}
</style>
