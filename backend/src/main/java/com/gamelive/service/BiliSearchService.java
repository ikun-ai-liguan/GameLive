package com.gamelive.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * B 站视频搜索服务（WBI 签名）。
 * 仅通过官方公开搜索接口按关键词检索视频元信息，返回标题、封面、UP 主与跳转链接。
 */
@Service
@RequiredArgsConstructor
public class BiliSearchService {

    private static final int[] MIXIN_KEY_ENC_TAB = {
            46, 47, 18, 2, 53, 8, 23, 32, 15, 50, 10, 31, 58, 3, 45, 35,
            27, 43, 5, 49, 33, 9, 42, 19, 29, 28, 14, 39, 12, 38, 41, 13,
            37, 48, 7, 16, 24, 55, 40, 61, 26, 17, 0, 1, 60, 51, 30, 4,
            22, 25, 54, 21, 56, 59, 6, 63, 57, 62, 11, 36, 20, 34, 44, 52
    };
    private static final String UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36";

    private final ObjectMapper objectMapper;
    private final RestTemplate restTemplate = new RestTemplate();
    private volatile String imgKey = "";
    private volatile String subKey = "";
    private volatile long keysExpireAt = 0;

    public List<Map<String, Object>> search(String keyword, int page) {
        try {
            ensureWbiKeys();
            long wts = System.currentTimeMillis() / 1000;
            TreeMap<String, String> params = new TreeMap<>();
            params.put("search_type", "video");
            params.put("keyword", keyword);
            params.put("page", String.valueOf(Math.max(1, page)));
            params.put("page_size", "12");
            params.put("wts", String.valueOf(wts));

            StringBuilder query = new StringBuilder();
            for (Map.Entry<String, String> e : params.entrySet()) {
                if (query.length() > 0) query.append('&');
                query.append(e.getKey()).append('=')
                        .append(URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8));
            }
            String salt = mixinKey(imgKey + subKey);
            String wRid = md5(query + salt);
            String url = "https://api.bilibili.com/x/web-interface/wbi/search/type?"
                    + query + "&w_rid=" + wRid;

            HttpHeaders headers = new HttpHeaders();
            headers.set("User-Agent", UA);
            headers.set("Referer", "https://search.bilibili.com/");
            headers.set("Origin", "https://search.bilibili.com");
            ResponseEntity<String> resp = restTemplate.exchange(
                    java.net.URI.create(url), HttpMethod.GET, new HttpEntity<>(headers), String.class);
            JsonNode root = objectMapper.readTree(resp.getBody());
            if (root.path("code").asInt() != 0) {
                // 密钥可能已轮换，清空后由调用方重试一次
                keysExpireAt = 0;
                return List.of();
            }
            JsonNode list = root.path("data").path("result");
            List<Map<String, Object>> videos = new ArrayList<>();
            if (list.isArray()) {
                for (JsonNode item : list) {
                    String bvid = item.path("bvid").asText();
                    if (bvid.isEmpty()) continue;
                    String title = clean(item.path("title").asText());
                    String pic = item.path("pic").asText().replace("http://", "https://");
                    videos.add(Map.of(
                            "bvid", bvid,
                            "title", title,
                            "author", clean(item.path("author").asText()),
                            "pic", pic,
                            "play", item.path("play").asText(),
                            "duration", item.path("duration").asText(),
                            "description", clean(item.path("description").asText()),
                            "videoUrl", "https://www.bilibili.com/video/" + bvid,
                            "source", "BILIBILI"
                    ));
                }
            }
            return videos;
        } catch (Exception e) {
            return List.of();
        }
    }

    private void ensureWbiKeys() {
        if (!imgKey.isEmpty() && System.currentTimeMillis() < keysExpireAt) return;
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.set("User-Agent", UA);
            ResponseEntity<String> resp = restTemplate.exchange(
                    java.net.URI.create("https://api.bilibili.com/x/web-interface/nav"),
                    HttpMethod.GET, new HttpEntity<>(headers), String.class);
            JsonNode wbi = objectMapper.readTree(resp.getBody()).path("data").path("wbi_img");
            imgKey = lastPathSegment(wbi.path("img_url").asText());
            subKey = lastPathSegment(wbi.path("sub_url").asText());
            keysExpireAt = System.currentTimeMillis() + 30 * 60 * 1000L;
        } catch (Exception ignored) {
            // 网络异常时保留旧密钥
        }
    }

    private String lastPathSegment(String url) {
        int slash = url.lastIndexOf('/');
        int dot = url.lastIndexOf('.');
        if (slash < 0) return "";
        return dot > slash ? url.substring(slash + 1, dot) : url.substring(slash + 1);
    }

    private String mixinKey(String raw) {
        if (raw.length() < 64) return raw;
        StringBuilder sb = new StringBuilder();
        for (int idx : MIXIN_KEY_ENC_TAB) sb.append(raw.charAt(idx));
        return sb.toString().substring(0, 32);
    }

    private String md5(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] bytes = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : bytes) sb.append(String.format("%02x", b & 0xff));
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private String clean(String text) {
        return text == null ? "" : text.replaceAll("<[^>]+>", "")
                .replace("&quot;", "\"").replace("&amp;", "&")
                .replace("&lt;", "<").replace("&gt;", ">").trim();
    }
}
