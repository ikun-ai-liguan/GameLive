package com.gamelive.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;

/**
 * 返回当前电脑的局域网 IP，供首页「手机扫码观看」生成可在手机打开的二维码。
 * 电脑用 localhost 打开网页时，二维码不能写 localhost（手机上的 localhost 指手机自己）。
 */
@RestController
@RequestMapping("/system")
public class LanInfoController {

    @GetMapping("/lan-ip")
    public ResponseEntity<?> getLanIp() {
        List<String> candidates = new ArrayList<>();
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces.hasMoreElements()) {
                NetworkInterface ni = interfaces.nextElement();
                if (ni.isLoopback() || !ni.isUp() || ni.isVirtual()) continue;
                String label = (ni.getName() + " " + ni.getDisplayName()).toLowerCase();
                Enumeration<InetAddress> addresses = ni.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    InetAddress addr = addresses.nextElement();
                    if (addr instanceof Inet4Address && !addr.isLoopbackAddress()
                            && !addr.isLinkLocalAddress() && !addr.isMulticastAddress()) {
                        String ip = addr.getHostAddress();
                        // 排除 VirtualBox / VMware 等常见虚拟网段
                        if (ip.startsWith("192.168.56.") || ip.startsWith("192.168.232.")
                                || label.contains("virtualbox") || label.contains("vmware")) {
                            continue;
                        }
                        String prefix = (label.contains("wlan") || label.contains("wi-fi")
                                || label.contains("wireless") || label.contains("无线")) ? "0_" : "1_";
                        candidates.add(prefix + ip);
                    }
                }
            }
        } catch (Exception ignored) {
            // 无可用网卡时返回空 IP，前端回退到当前地址
        }
        candidates.sort(String::compareTo);
        String ip = candidates.isEmpty() ? "" : candidates.get(0).substring(2);
        return ResponseEntity.ok(Map.of("code", 200, "message", "操作成功",
                "data", Map.of("ip", ip)));
    }
}
