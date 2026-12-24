package com.gamelive.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * AI 兴趣标签识别服务。
 * 配置了 AI_API_KEY 时调用 OpenAI 兼容大模型做语义标签抽取；
 * 未配置时使用内置语义词典与关键词组合引擎，保证离线演示同样可用。
 */
@Service
@RequiredArgsConstructor
public class InterestTagService {

    private final ObjectMapper objectMapper;
    private final RestTemplate restTemplate = new RestTemplate();

    private record Rule(String category, String tagName, List<String> tokens, List<String> keywordTemplates) {}

    private static final List<Rule> RULES = List.of(
            new Rule("电竞二创", "LPL / 娘化职业选手 AI 短剧",
                    List.of("lpl", "lck", "lol", "英雄联盟", "职业选手", "娘化", "电竞", "选手", "blg", "tes"),
                    List.of("LPL 娘化", "职业选手 娘化", "LOL 娘化 AI")),
            new Rule("修仙爽文", "修仙 / 爽文 AI 创作",
                    List.of("修仙", "仙侠", "爽文", "玄幻", "筑基", "飞升", "小说"),
                    List.of("修仙 AI", "爽文 动画", "修仙 短剧")),
            new Rule("科幻未来", "科幻 / 赛博 AI 创作",
                    List.of("科幻", "赛博", "机甲", "太空", "星际", "未来", "末世"),
                    List.of("科幻 AI", "赛博朋克 AI", "科幻 短片")),
            new Rule("娱乐剧情", "娱乐 / 剧情 AI 短剧",
                    List.of("娱乐", "剧情", "搞笑", "沙雕", "段子", "综艺", "鬼畜", "反转", "短剧"),
                    List.of("AI 搞笑 短剧", "AI 剧情动画", "沙雕 AI 视频")),
            new Rule("游戏内容", "游戏实况 / 二创",
                    List.of("原神", "王者荣耀", "cs2", "永劫无间", "游戏", "实况", "攻略", "解说", "峡谷"),
                    List.of("原神 AI", "王者荣耀 二创", "游戏 AI")),
            new Rule("AI 创作", "AI 视频 / AI 绘画",
                    List.of("ai", "人工智能", "创作", "生成", "绘画", "配音", "二创", "换脸"),
                    List.of("AI 动画", "AI 短剧", "AI 视频"))
    );

    public Map<String, Object> analyze(String prompt) {
        String text = prompt == null ? "" : prompt.trim();
        if (text.isEmpty()) return Map.of("summary", "请输入你感兴趣的内容", "tags", List.of(), "keywords", List.of());

        String apiKey = System.getenv("AI_API_KEY");
        if (apiKey != null && !apiKey.isBlank()) {
            try {
                Map<String, Object> aiResult = analyzeByLlm(text, apiKey);
                if (aiResult != null && !((List<?>) aiResult.getOrDefault("tags", List.of())).isEmpty()) {
                    return aiResult;
                }
            } catch (Exception ignored) {
                // 大模型不可用时自动降级为本地语义识别
            }
        }
        return analyzeLocally(text);
    }

    private Map<String, Object> analyzeByLlm(String prompt, String apiKey) throws Exception {
        String url = System.getenv().getOrDefault("AI_API_URL", "https://api.deepseek.com/v1/chat/completions");
        String model = System.getenv().getOrDefault("AI_MODEL", "deepseek-chat");
        String system = "你是视频内容推荐系统的标签抽取器。根据用户描述的兴趣，输出 JSON（不要 markdown）："
                + "{\"tags\":[{\"tag\":\"简短标签名\",\"category\":\"类别\",\"keywords\":[\"适合在B站搜索的关键词1\",\"关键词2\"]}]}。"
                + "最多 5 个标签，每个标签 1-2 个高命中率搜索关键词，关键词要具体、贴合中文视频平台搜索习惯。";

        Map<String, Object> body = Map.of(
                "model", model,
                "temperature", 0.3,
                "response_format", Map.of("type", "json_object"),
                "messages", List.of(
                        Map.of("role", "system", "content", system),
                        Map.of("role", "user", "content", prompt)
                )
        );
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(apiKey);
        ResponseEntity<String> resp = restTemplate.exchange(
                url, HttpMethod.POST, new HttpEntity<>(objectMapper.writeValueAsString(body), headers), String.class);
        JsonNode choices = objectMapper.readTree(resp.getBody()).path("choices");
        if (!choices.isArray() || choices.isEmpty()) return null;
        String content = choices.get(0).path("message").path("content").asText();
        JsonNode parsed = objectMapper.readTree(content);
        List<Map<String, Object>> tags = new ArrayList<>();
        Set<String> seenKeywords = new LinkedHashSet<>();
        for (JsonNode t : parsed.path("tags")) {
            String tag = t.path("tag").asText().trim();
            String category = t.path("category").asText("兴趣").trim();
            List<String> keywords = new ArrayList<>();
            for (JsonNode k : t.path("keywords")) {
                String kw = k.asText().trim();
                if (!kw.isEmpty() && seenKeywords.add(kw)) keywords.add(kw);
            }
            if (!tag.isEmpty() && !keywords.isEmpty()) {
                tags.add(Map.of("tag", tag, "category", category, "keywords", keywords, "engine", "AI 大模型"));
            }
            if (tags.size() >= 5) break;
        }
        return Map.of(
                "summary", "AI 已识别 " + tags.size() + " 个兴趣标签，正在检索对应内容",
                "tags", tags,
                "keywords", new ArrayList<>(seenKeywords),
                "engine", "AI 大模型"
        );
    }

    private Map<String, Object> analyzeLocally(String prompt) {
        String lower = prompt.toLowerCase();
        List<Map<String, Object>> tags = new ArrayList<>();
        Set<String> keywords = new LinkedHashSet<>();

        for (Rule rule : RULES) {
            boolean hit = rule.tokens().stream().anyMatch(lower::contains);
            if (!hit) continue;
            List<String> kws = new ArrayList<>();
            for (String template : rule.keywordTemplates()) {
                if (keywords.add(template)) kws.add(template);
            }
            tags.add(Map.of("tag", rule.tagName(), "category", rule.category(),
                    "keywords", kws, "engine", "语义标签引擎"));
            if (tags.size() >= 5) break;
        }

        // 对用户原话分句，补充个性化搜索词，保证任意题材都能检索
        String[] segments = prompt.split("[，,。；;、\\s]+|(?:还有|以及|或者|和|跟|与)");
        for (String seg : segments) {
            String clean = seg.replaceAll("^(我喜欢|我想看|收藏|找一些|搜索|想看|来点|关于)", "")
                    .replaceAll("(的视频|的短剧|类内容|内容|相关|之类|类的)$", "").trim();
            if (clean.length() < 2 || clean.length() > 30) continue;
            String kw = clean.contains("AI") || clean.contains("ai") ? clean : clean + " AI 视频";
            if (keywords.size() >= 8) break;
            keywords.add(kw);
        }

        if (tags.isEmpty()) {
            String fallback = prompt.length() > 30 ? prompt.substring(0, 30) : prompt;
            tags.add(Map.of("tag", fallback, "category", "自定义兴趣",
                    "keywords", List.of(fallback), "engine", "语义标签引擎"));
            keywords.add(fallback);
        }

        return Map.of(
                "summary", "已识别 " + tags.size() + " 个兴趣标签，将自动检索 " + keywords.size() + " 组关键词",
                "tags", tags,
                "keywords", new ArrayList<>(keywords),
                "engine", "语义标签引擎"
        );
    }
}
