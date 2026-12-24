/**
 * 真实直播源配置（B 站官方直播嵌入播放器）
 * 使用官方 iframe 嵌入，不转存、不二次分发直播流，仅用于课程作业演示。
 * 后端 live_room.stream_key 以 "bili:" 开头时，自动接入对应房间号。
 */
export const BILI_PLAYER_BASE = 'https://www.bilibili.com/blackboard/live/live-activity-player.html'

export const BILI_LIVE_SOURCES = [
  {
    id: 'lol',
    game: '英雄联盟',
    anchor: '老实憨厚的笑笑',
    title: '德云色 14点柱神决赛',
    roomId: 545068,
    localRoomId: 1
  },
  {
    id: 'genshin',
    game: '原神',
    anchor: 'Yommyko',
    title: '从0开始的原神生活之水仙十字',
    roomId: 21263282,
    localRoomId: 2
  },
  {
    id: 'hok',
    game: '王者荣耀',
    anchor: '是鹿Lu吖',
    title: '国服露娜高胜率带粉上车',
    roomId: 27245513,
    localRoomId: 3
  }
]

export const buildBiliEmbedUrl = (roomId, quality = 0) =>
  `${BILI_PLAYER_BASE}?cid=${encodeURIComponent(roomId)}&quality=${quality}`

/** 从后端 stream_key 解析 B 站房间号，例如 bili:545068 -> 545068 */
export const parseBiliRoomId = (streamKey) => {
  const key = String(streamKey || '')
  if (!key.startsWith('bili:')) return ''
  return key.slice(5).trim()
}
