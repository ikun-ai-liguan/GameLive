package com.gamelive.controller;

import com.gamelive.service.BiliSearchService;
import com.gamelive.service.InterestTagService;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * AI 兴趣发现与视频收藏夹：
 * 输入自然语言兴趣 -> AI 识别标签 -> 按标签关键词检索 B 站视频 -> 自动存入收藏夹。
 */
@RestController
@RequestMapping("/discovery")
@RequiredArgsConstructor
public class DiscoveryController {

    private final InterestTagService interestTagService;
    private final BiliSearchService biliSearchService;
    private final JdbcTemplate jdbcTemplate;

    @SuppressWarnings("unchecked")
    @PostMapping("/analyze")
    public Map<String, Object> analyze(@RequestBody Map<String, Object> body) {
        return interestTagService.analyze(String.valueOf(body.getOrDefault("prompt", "")));
    }

    @GetMapping("/search")
    public Map<String, Object> search(@RequestParam String keyword,
                                      @RequestParam(defaultValue = "1") int page) {
        List<Map<String, Object>> videos = biliSearchService.search(keyword, page);
        return Map.of("code", 200, "message", "操作成功", "data", Map.of(
                "keyword", keyword, "videos", videos, "count", videos.size()));
    }

    @SuppressWarnings("unchecked")
    @PostMapping("/auto-collect")
    public Map<String, Object> autoCollect(@RequestBody Map<String, Object> body) {
        String prompt = String.valueOf(body.getOrDefault("prompt", ""));
        int maxPerTag = Math.min(6, Math.max(1,
                ((Number) body.getOrDefault("maxPerTag", 3)).intValue()));
        Map<String, Object> analysis = interestTagService.analyze(prompt);
        List<Map<String, Object>> tags = (List<Map<String, Object>>) analysis.getOrDefault("tags", List.of());

        Set<String> seenBvid = new HashSet<>();
        List<Map<String, Object>> collected = new ArrayList<>();

        // 保存识别出的兴趣标签
        for (Map<String, Object> tag : tags) {
            String name = String.valueOf(tag.getOrDefault("tag", ""));
            String category = String.valueOf(tag.getOrDefault("category", ""));
            String keywords = String.join(" ", (List<String>) tag.getOrDefault("keywords", List.of()));
            if (!name.isBlank()) {
                jdbcTemplate.update("INSERT INTO favorite_tag (tag_name, category, keywords, create_time) VALUES (?, ?, ?, NOW())",
                        name.length() > 50 ? name.substring(0, 50) : name,
                        category.length() > 30 ? category.substring(0, 30) : category,
                        keywords.length() > 250 ? keywords.substring(0, 250) : keywords);
            }
        }

        // 按标签关键词逐组检索 B 站视频并自动收藏
        for (Map<String, Object> tag : tags) {
            String tagName = String.valueOf(tag.getOrDefault("tag", ""));
            List<String> keywords = (List<String>) tag.getOrDefault("keywords", List.of());
            int addedForTag = 0;
            for (String kw : keywords) {
                if (addedForTag >= maxPerTag) break;
                for (Map<String, Object> video : biliSearchService.search(kw, 1)) {
                    if (addedForTag >= maxPerTag) break;
                    String bvid = String.valueOf(video.get("bvid"));
                    if (!seenBvid.add(bvid) || !isGoodTitle(String.valueOf(video.getOrDefault("title", "")))) continue;
                    saveFavorite(video, tagName, kw);
                    Map<String, Object> item = new LinkedHashMap<>(video);
                    item.put("tag", tagName);
                    item.put("matchedKeyword", kw);
                    collected.add(item);
                    addedForTag++;
                }
            }
            // 该标签首批结果加满后即停止，避免请求过多
            if (addedForTag > 0) continue;
        }

        return Map.of("code", 200, "message", "操作成功", "data", Map.of(
                "summary", analysis.getOrDefault("summary", ""),
                "engine", analysis.getOrDefault("engine", "语义标签引擎"),
                "tags", tags,
                "videos", collected,
                "count", collected.size()));
    }

    private void saveFavorite(Map<String, Object> video, String tag, String keyword) {
        String title = truncate(String.valueOf(video.getOrDefault("title", "")), 240);
        String author = truncate(String.valueOf(video.getOrDefault("author", "")), 90);
        String pic = truncate(String.valueOf(video.getOrDefault("pic", "")), 480);
        String play = truncate(String.valueOf(video.getOrDefault("play", "")), 40);
        String duration = truncate(String.valueOf(video.getOrDefault("duration", "")), 30);
        String url = truncate(String.valueOf(video.getOrDefault("videoUrl", "")), 480);
        String bvid = truncate(String.valueOf(video.getOrDefault("bvid", "")), 30);
        jdbcTemplate.update(
                "INSERT INTO favorite_video (bvid, title, author, pic, play_count, duration, tags, keyword, video_url, source, create_time) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'BILIBILI', NOW())",
                bvid, title, author, pic, play, duration,
                truncate(tag + " | " + keyword, 240), truncate(keyword, 240), url);
    }

    /** 过滤搜索结果中的乱码、URL 编码与无意义哈希标题 */
    private boolean isGoodTitle(String title) {
        if (title == null || title.length() < 4) return false;
        if (title.contains("%e") || title.contains("%E")) return false;
        if (title.matches("[0-9a-fA-F-]{16,}")) return false;
        if (title.matches(".*(新闻|治理|红线|通报|央视|新华社|被处理|不良|低俗).*")) return false;
        int chinese = 0;
        for (char c : title.toCharArray()) {
            if (c >= 0x4e00 && c <= 0x9fff) chinese++;
        }
        return chinese >= 2;
    }

    private String truncate(String s, int max) {
        return s == null ? "" : (s.length() > max ? s.substring(0, max) : s);
    }

    @GetMapping("/favorites")
    public Map<String, Object> favorites(@RequestParam(required = false) String tag) {
        List<Map<String, Object>> list;
        if (tag != null && !tag.isBlank()) {
            list = jdbcTemplate.queryForList(
                    "SELECT * FROM favorite_video WHERE tags LIKE ? ORDER BY id DESC LIMIT 200", "%" + tag + "%");
        } else {
            list = jdbcTemplate.queryForList("SELECT * FROM favorite_video ORDER BY id DESC LIMIT 200");
        }
        return Map.of("code", 200, "message", "操作成功", "data", list);
    }

    @SuppressWarnings("unchecked")
    @PostMapping("/favorites")
    public Map<String, Object> addFavorite(@RequestBody Map<String, Object> body) {
        String bvid = String.valueOf(body.getOrDefault("bvid", ""));
        if (bvid.isBlank()) return Map.of("code", 400, "message", "缺少视频编号");
        Integer exists = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM favorite_video WHERE bvid = ?", Integer.class, bvid);
        if (exists != null && exists > 0) {
            return Map.of("code", 200, "message", "已在收藏夹中", "data", Map.of("added", false));
        }
        saveFavorite(body, String.valueOf(body.getOrDefault("tag", "手动收藏")),
                String.valueOf(body.getOrDefault("matchedKeyword", "")));
        return Map.of("code", 200, "message", "收藏成功", "data", Map.of("added", true));
    }

    @DeleteMapping("/favorites/{id}")
    public Map<String, Object> deleteFavorite(@PathVariable Long id) {
        jdbcTemplate.update("DELETE FROM favorite_video WHERE id = ?", id);
        return Map.of("code", 200, "message", "已取消收藏");
    }

    @GetMapping("/tags")
    public Map<String, Object> tags() {
        return Map.of("code", 200, "message", "操作成功",
                "data", jdbcTemplate.queryForList("SELECT * FROM favorite_tag ORDER BY id DESC LIMIT 50"));
    }
}
