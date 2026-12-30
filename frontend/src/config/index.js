import { reactive } from 'vue'

/**
 * 运行时服务端配置。
 * 优先级：localStorage 手动覆盖 > 局域网自动推导 > public/app-config.json > 内置默认值。
 * 手机通过宿舍 WiFi 打开电脑 IP 时，自动把地址里的 localhost 替换成当前主机，
 * 无需在「设置」页手动填写局域网 IP；如需指定其它服务器仍可手动覆盖。
 */
export const STORAGE_KEY = 'gamelive_server_config'

export const DEFAULT_CONFIG = {
  apiBaseUrl: 'http://localhost:8080/api',
  wsBaseUrl: 'ws://localhost:8080',
  flvPrefix: 'http://localhost:8081/live/',
  rtmpPrefix: 'rtmp://localhost:1935/live/'
}

const KEYS = Object.keys(DEFAULT_CONFIG)

// 使用 reactive 对象，方便界面实时响应配置变化
export const serverConfig = reactive({ ...DEFAULT_CONFIG })

let fileConfig = {}
let loaded = false

// 只接受非空字符串，避免错误配置把地址清空
const normalize = (raw) => {
  const result = {}
  if (!raw || typeof raw !== 'object') return result
  KEYS.forEach((key) => {
    const value = raw[key]
    if (typeof value === 'string' && value.trim()) {
      result[key] = value.trim()
    }
  })
  return result
}

const isLocalHost = (host) =>
  !host || host === 'localhost' || host === '127.0.0.1' || host === '[::1]'

/** 手机/局域网访问时按当前主机名自动推导服务端地址，实现零配置演示 */
export const deriveLanConfig = () => {
  if (typeof window === 'undefined') return {}
  const host = window.location.hostname
  if (isLocalHost(host)) return {}
  const replaceHost = (url) => String(url).replace('localhost', host)
  return {
    apiBaseUrl: replaceHost(DEFAULT_CONFIG.apiBaseUrl),
    wsBaseUrl: replaceHost(DEFAULT_CONFIG.wsBaseUrl),
    flvPrefix: replaceHost(DEFAULT_CONFIG.flvPrefix),
    rtmpPrefix: replaceHost(DEFAULT_CONFIG.rtmpPrefix)
  }
}

/** 当前页面的分享地址，用于生成手机扫码二维码 */
export const getShareUrl = () => {
  if (typeof window === 'undefined') return ''
  return window.location.origin + '/'
}

/**
 * 手机扫码专用地址：电脑以 localhost 打开时，手机上的 localhost 指向手机自身，
 * 所以向后端查询本机局域网 IP 并替换，保证手机扫码即可打开。
 */
export const getShareUrlAsync = async () => {
  if (typeof window === 'undefined') return ''
  const origin = window.location.origin
  if (!isLocalHost(window.location.hostname)) return origin + '/'
  try {
    const response = await fetch(`${getApiBaseUrl()}/system/lan-ip`, { cache: 'no-store' })
    if (response.ok) {
      const result = await response.json()
      const ip = result?.data?.ip
      if (ip && /^\d+(\.\d+){3}$/.test(ip)) {
        const port = window.location.port ? `:${window.location.port}` : ''
        return `${window.location.protocol}//${ip}${port}/`
      }
    }
  } catch (error) {
    // 后端不可用时回退到当前地址
  }
  return origin + '/'
}

const readOverride = () => {
  try {
    return normalize(JSON.parse(localStorage.getItem(STORAGE_KEY) || '{}'))
  } catch (error) {
    return {}
  }
}

const writeOverride = (config) => {
  const payload = {}
  KEYS.forEach((key) => {
    payload[key] = config[key]
  })
  localStorage.setItem(STORAGE_KEY, JSON.stringify(payload))
}

/**
 * 应用启动时调用：读取 app-config.json，再叠加本地覆盖。
 * 网络失败时静默降级到内置默认值，保证 App 仍能打开。
 */
export const loadConfig = async () => {
  try {
    const response = await fetch('/app-config.json', { cache: 'no-store' })
    if (response.ok) {
      fileConfig = normalize(await response.json())
    }
  } catch (error) {
    fileConfig = {}
  }
  Object.assign(serverConfig, DEFAULT_CONFIG, fileConfig, deriveLanConfig(), readOverride())
  loaded = true
  return serverConfig
}

/** 保存用户自定义地址，立即生效并持久化 */
export const saveServerConfig = (config = {}) => {
  const next = normalize(config)
  Object.assign(serverConfig, next)
  writeOverride(serverConfig)
  loaded = true
  return { ...serverConfig }
}

/** 恢复为 app-config.json（或内置默认）里的地址 */
export const resetServerConfig = () => {
  localStorage.removeItem(STORAGE_KEY)
  Object.assign(serverConfig, DEFAULT_CONFIG, fileConfig, deriveLanConfig())
  loaded = true
  return { ...serverConfig }
}

export const isConfigLoaded = () => loaded

export const getCurrentConfig = () => ({ ...serverConfig })

export const getApiBaseUrl = () => serverConfig.apiBaseUrl || DEFAULT_CONFIG.apiBaseUrl
export const getWsBaseUrl = () => serverConfig.wsBaseUrl || DEFAULT_CONFIG.wsBaseUrl
export const getFlvPrefix = () => serverConfig.flvPrefix || DEFAULT_CONFIG.flvPrefix
export const getRtmpPrefix = () => serverConfig.rtmpPrefix || DEFAULT_CONFIG.rtmpPrefix
