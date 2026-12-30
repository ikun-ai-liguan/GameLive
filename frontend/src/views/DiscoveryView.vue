<template>
  <div class="discovery">
    <el-card class="hero">
      <template #header>
        <div class="hero-head">
          <span><el-icon><MagicStick /></el-icon> AI 兴趣雷达 · 自动找视频并收藏</span>
          <el-tag type="success" size="small">{{ engineLabel }}</el-tag>
        </div>
      </template>

      <p class="desc">用一句话说出你喜欢的内容，AI 自动识别兴趣标签，按标签到 B 站搜索相关视频并放进收藏夹。</p>

      <el-input
        v-model="prompt"
        type="textarea"
        :rows="3"
        maxlength="300"
        show-word-limit
        placeholder="例如：我喜欢 LPL 娘化职业选手形象的 AI 短剧，还有修仙、科幻、爽文、娱乐剧情类的 AI 创作"
      />

      <div class="presets">
        <span class="presets-label">试试这些：</span>
        <el-tag
          v-for="p in presets"
          :key="p"
          size="small"
          effect="plain"
          class="preset-tag"
          @click="prompt = p"
        >{{ p }}</el-tag>
      </div>

      <div class="hero-actions">
        <el-button type="primary" :loading="collecting" @click="autoCollect">
          <el-icon><MagicStick /></el-icon> AI 识别标签并自动搜索收藏
        </el-button>
        <el-button :loading="analyzing" @click="analyzeOnly">只看 AI 识别的标签</el-button>
      </div>

      <div v-if="tags.length" class="tag-result">
        <div class="tag-result-title">{{ summary }}</div>
        <div class="tag-chips">
          <el-tooltip v-for="t in tags" :key="t.tag" :content="(t.keywords || []).join(' / ')" placement="top">
            <el-tag type="primary" effect="light" class="interest-tag">
              {{ t.tag }} <small>{{ t.category }}</small>
            </el-tag>
          </el-tooltip>
        </div>
      </div>
    </el-card>

    <el-card class="results">
      <div class="tabs-bar">
        <el-radio-group v-model="tab" size="small">
          <el-radio-button value="search">AI 搜索结果（{{ results.length }}）</el-radio-button>
          <el-radio-button value="favorites">我的收藏夹（{{ favorites.length }}）</el-radio-button>
        </el-radio-group>

        <div class="manual-search">
          <el-input
            v-model="keyword"
            placeholder="也可以直接输入关键词搜索 B 站视频"
            clearable
            size="small"
            @keyup.enter="manualSearch"
          >
            <template #prefix><el-icon><Search /></el-icon></template>
          </el-input>
          <el-button size="small" type="primary" :loading="searching" @click="manualSearch">搜索</el-button>
        </div>
      </div>

      <div v-if="tab === 'favorites' && favorites.length" class="filter-row">
        <el-tag size="small" :type="filterTag === '' ? 'primary' : 'info'" effect="plain" @click="filterFavorites('')">全部</el-tag>
        <el-tag
          v-for="t in favoriteTags"
          :key="t.id"
          size="small"
          :type="filterTag === t.tag_name ? 'primary' : 'info'"
          effect="plain"
          @click="filterFavorites(t.tag_name)"
        >{{ t.tag_name }}</el-tag>
      </div>

      <div v-loading="collecting || searching" class="video-grid">
        <el-card v-for="v in shownVideos" :key="v.bvid || v.id" class="video-card" shadow="hover">
          <a :href="v.videoUrl || v.video_url" target="_blank" rel="noopener noreferrer" class="cover-link">
            <div class="cover">
              <img :src="v.pic" :alt="v.title" loading="lazy" @error="e => e.target.style.display = 'none'" />
              <span v-if="v.duration" class="duration">{{ v.duration }}</span>
            </div>
            <div class="video-title">{{ v.title }}</div>
          </a>
          <div class="video-meta">
            <span>UP：{{ v.author }}</span>
            <span>▶ {{ formatPlay(v.play ?? v.play_count) }}</span>
          </div>
          <div v-if="v.tag || v.tags" class="video-tag">
            <el-tag size="small" type="warning" effect="plain">{{ v.tag || v.tags }}</el-tag>
          </div>
          <div class="video-actions">
            <el-button
              v-if="tab === 'search'"
              size="small"
              :type="isFavorited(v.bvid) ? 'success' : 'primary'"
              plain
              @click="favoriteOne(v)"
            >{{ isFavorited(v.bvid) ? '已收藏' : '收藏' }}</el-button>
            <el-button v-else size="small" text type="danger" @click="removeFavorite(v.id)">移除</el-button>
            <el-button size="small" text tag="a" :href="v.videoUrl || v.video_url" target="_blank" rel="noopener noreferrer">
              去 B 站看 ↗
            </el-button>
          </div>
        </el-card>
      </div>

      <el-empty
        v-if="!collecting && !searching && shownVideos.length === 0"
        description="点上方「AI 识别标签并自动搜索收藏」，或输入关键词搜索"
      />
    </el-card>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import request from '@/api/request'

const presets = [
  '我喜欢 LPL 娘化职业选手形象的 AI 短剧',
  '修仙、爽文、玄幻题材的 AI 动画短片',
  '科幻、赛博朋克、机甲类 AI 创作视频',
  '娱乐、剧情、搞笑反转类 AI 短剧',
  '原神、王者荣耀游戏二创 AI 视频'
]

const prompt = ref(presets[0])
const keyword = ref('')
const tab = ref('search')
const analyzing = ref(false)
const collecting = ref(false)
const searching = ref(false)
const tags = ref([])
const summary = ref('')
const engineLabel = ref('语义标签引擎（可接入大模型）')
const results = ref([])
const favorites = ref([])
const favoriteTags = ref([])
const filterTag = ref('')

const shownVideos = computed(() => tab.value === 'favorites' ? favorites.value : results.value)

const analyzeOnly = async () => {
  if (!prompt.value.trim()) {
    ElMessage.warning('先写点你感兴趣的内容')
    return
  }
  analyzing.value = true
  try {
    const data = await request.post('/discovery/analyze', { prompt: prompt.value.trim() })
    tags.value = data.tags || []
    summary.value = data.summary || ''
    engineLabel.value = data.engine || '语义标签引擎'
    ElMessage.success('已识别兴趣标签')
  } catch (error) {
    // 拦截器已提示
  } finally {
    analyzing.value = false
  }
}

const autoCollect = async () => {
  if (!prompt.value.trim()) {
    ElMessage.warning('先写点你感兴趣的内容')
    return
  }
  collecting.value = true
  tab.value = 'search'
  try {
    const data = await request.post('/discovery/auto-collect', {
      prompt: prompt.value.trim(),
      maxPerTag: 3
    })
    tags.value = data.tags || []
    summary.value = data.summary || ''
    engineLabel.value = data.engine || '语义标签引擎'
    results.value = data.videos || []
    await loadFavorites()
    ElMessage.success(`AI 已自动收藏 ${data.count || 0} 个相关视频`)
  } catch (error) {
    // 拦截器已提示
  } finally {
    collecting.value = false
  }
}

const manualSearch = async () => {
  if (!keyword.value.trim()) {
    ElMessage.warning('请输入搜索关键词')
    return
  }
  searching.value = true
  tab.value = 'search'
  try {
    const data = await request.get('/discovery/search', { params: { keyword: keyword.value.trim() } })
    results.value = data.videos || []
    if (!results.value.length) ElMessage.warning('没有搜到相关视频，换个关键词试试')
  } catch (error) {
    // 拦截器已提示
  } finally {
    searching.value = false
  }
}

const loadFavorites = async (tag = '') => {
  try {
    favorites.value = await request.get('/discovery/favorites', { params: tag ? { tag } : {} })
    favoriteTags.value = await request.get('/discovery/tags')
  } catch (error) {
    favorites.value = []
  }
}

const filterFavorites = (tag) => {
  filterTag.value = tag
  loadFavorites(tag)
}

const isFavorited = (bvid) => favorites.value.some((f) => f.bvid === bvid)

const favoriteOne = async (video) => {
  if (isFavorited(video.bvid)) {
    ElMessage.info('已经在收藏夹里了')
    return
  }
  try {
    await request.post('/discovery/favorites', {
      ...video,
      tag: video.tag || '手动收藏',
      matchedKeyword: video.matchedKeyword || keyword.value
    })
    await loadFavorites()
    ElMessage.success('已加入收藏夹')
  } catch (error) {
    // 拦截器已提示
  }
}

const removeFavorite = async (id) => {
  try {
    await request.delete(`/discovery/favorites/${id}`)
    await loadFavorites(filterTag.value)
    ElMessage.success('已移除')
  } catch (error) {
    // 拦截器已提示
  }
}

const formatPlay = (val) => {
  const n = Number(val)
  if (!Number.isFinite(n)) return String(val || '0')
  if (n >= 10000) return `${(n / 10000).toFixed(1)}万`
  return String(n)
}

onMounted(() => loadFavorites())
</script>

<style scoped>
.discovery { max-width: 1280px; margin: 0 auto; }
.hero { margin-bottom: 16px; }
.hero-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; font-weight: 600; }
.hero-head .el-icon { margin-right: 6px; vertical-align: -2px; }
.desc { margin: 0 0 12px; color: #606266; font-size: 13px; }
.presets { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; margin: 12px 0; }
.presets-label { font-size: 12px; color: #909399; }
.preset-tag { cursor: pointer; }
.hero-actions { display: flex; gap: 10px; flex-wrap: wrap; }
.tag-result { margin-top: 16px; padding: 12px 14px; border-radius: 8px; background: #f0f7ff; }
.tag-result-title { font-size: 13px; color: #214e86; margin-bottom: 8px; }
.tag-chips { display: flex; gap: 8px; flex-wrap: wrap; }
.interest-tag small { opacity: .75; margin-left: 4px; }
.tabs-bar { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; margin-bottom: 14px; }
.manual-search { display: flex; gap: 8px; max-width: 420px; flex: 1; min-width: 220px; }
.filter-row { display: flex; gap: 6px; flex-wrap: wrap; margin-bottom: 14px; }
.filter-row .el-tag { cursor: pointer; }
.video-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(230px, 1fr)); gap: 14px; }
.video-card { overflow: hidden; }
.cover-link { text-decoration: none; color: inherit; }
.cover { position: relative; height: 130px; background: linear-gradient(135deg, #1e3a5f 0%, #0f172a 100%); border-radius: 6px; overflow: hidden; }
.cover img { width: 100%; height: 100%; object-fit: cover; }
.duration { position: absolute; right: 6px; bottom: 6px; background: rgba(0,0,0,.7); color: #fff; font-size: 11px; padding: 1px 5px; border-radius: 3px; }
.video-title { margin-top: 8px; font-size: 13px; font-weight: 600; line-height: 1.45; height: 38px; overflow: hidden; display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; }
.video-meta { display: flex; justify-content: space-between; gap: 8px; color: #909399; font-size: 12px; margin-top: 6px; }
.video-tag { margin-top: 6px; }
.video-actions { display: flex; align-items: center; justify-content: space-between; margin-top: 10px; gap: 4px; }
@media (max-width: 768px) {
  .video-grid { grid-template-columns: repeat(2, 1fr); gap: 10px; }
  .cover { height: 100px; }
  .manual-search { max-width: none; width: 100%; }
}
</style>
