package com.gamelive.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestTemplate;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 演示用真实直播源代理：从 B 站公开接口获取官方 HTTP-FLV 直播地址，
 * 并由后端转发直播流给前端 flv.js 播放。仅作课程作业演示，不落盘、不转存、不二次分发。
 */
@RestController
@RequestMapping("/live")
@RequiredArgsConstructor
public class BiliLiveController {

    private static final String UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36";
    private static final RestTemplate REST_TEMPLATE = new RestTemplate();

    private final ObjectMapper objectMapper;

    /** 获取官方 FLV 地址（调试用） */
    @GetMapping("/bili-playurl")
    public ResponseEntity<?> getBiliPlayUrl(@RequestParam Long roomId) throws Exception {
        try {
            List<String> urls = fetchCdnUrls(roomId);
            if (!urls.isEmpty()) {
                return ResponseEntity.ok(Map.of("code", 200, "message", "操作成功",
                        "data", Map.of("url", urls.get(0))));
            }
            return ResponseEntity.ok(Map.of("code", 404, "message", "该直播间当前未开播或暂无可用直播流"));
        } catch (Exception e) {
            return ResponseEntity.ok(Map.of("code", 500,
                    "message", "获取真实直播源失败：" + e.getMessage()));
        }
    }

    /** 后端转发 B 站官方 FLV 流，避免浏览器跨域与 CDN Referer 防盗链限制 */
    @GetMapping("/bili-stream")
    public void streamBili(@RequestParam Long roomId,
                           HttpServletRequest request,
                           HttpServletResponse response) throws Exception {
        List<String> urls;
        try {
            urls = fetchCdnUrls(roomId);
        } catch (Exception e) {
            response.sendError(HttpServletResponse.SC_BAD_GATEWAY, "获取直播源失败");
            return;
        }
        if (urls.isEmpty()) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND, "直播间当前未开播");
            return;
        }
        String range = request.getHeader("Range");
        boolean connected = false;
        for (String cdnUrl : urls) {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(cdnUrl).openConnection();
                conn.setRequestProperty("User-Agent", UA);
                conn.setRequestProperty("Referer", "https://live.bilibili.com/");
                if (range != null && !range.isEmpty()) {
                    conn.setRequestProperty("Range", range);
                }
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(15000);
                if (conn.getResponseCode() >= 400) {
                    conn.disconnect();
                    continue;
                }
                connected = true;
                response.setStatus(HttpServletResponse.SC_OK);
                response.setContentType("video/x-flv");
                response.setHeader("Cache-Control", "no-store");
                response.setHeader("Access-Control-Allow-Origin", "*");
                try (InputStream in = conn.getInputStream();
                     OutputStream out = response.getOutputStream()) {
                    byte[] buffer = new byte[8192];
                    int len;
                    while ((len = in.read(buffer)) != -1) {
                        out.write(buffer, 0, len);
                        out.flush();
                    }
                }
                return;
            } catch (Exception e) {
                if (conn != null) conn.disconnect();
                if (response.isCommitted()) return;
            }
        }
        if (!connected && !response.isCommitted()) {
            response.sendError(HttpServletResponse.SC_BAD_GATEWAY, "直播源暂时不可用");
        }
    }

    private List<String> fetchCdnUrls(Long roomId) throws Exception {
        HttpHeaders headers = new HttpHeaders();
        headers.set("User-Agent", UA);
        headers.set("Referer", "https://live.bilibili.com/");
        String target = "https://api.live.bilibili.com/room/v1/Room/playUrl?cid="
                + roomId + "&qn=80&platform=web";
        ResponseEntity<String> response = REST_TEMPLATE.exchange(
                target, HttpMethod.GET, new HttpEntity<>(headers), String.class);
        JsonNode root = objectMapper.readTree(response.getBody());
        JsonNode durl = root.path("data").path("durl");
        List<String> urls = new ArrayList<>();
        if (durl.isArray()) {
            for (JsonNode node : durl) {
                String url = node.path("url").asText();
                if (!url.isEmpty()) urls.add(url);
            }
        }
        return urls;
    }
}
