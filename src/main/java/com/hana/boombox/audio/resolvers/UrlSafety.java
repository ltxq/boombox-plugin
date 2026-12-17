package com.hana.boombox.audio.resolvers;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;

/**
 * ป้องกัน SSRF: ไม่ให้ผู้เล่นสั่งเซิร์ฟเวอร์ไปเรียก URL ภายในเครื่อง/เครือข่ายภายใน
 * (เช่น http://127.0.0.1, http://192.168.x.x, http://169.254.169.254 ของผู้ให้บริการคลาวด์)
 */
public final class UrlSafety {

    private UrlSafety() {}

    /** true ถ้าเป็น URL http/https ที่ host ชี้ไปยัง IP สาธารณะเท่านั้น */
    public static boolean isSafePublicUrl(String url) {
        if (url == null) return false;
        try {
            URI uri = URI.create(url.trim());
            String scheme = uri.getScheme();
            if (scheme == null) return false;
            scheme = scheme.toLowerCase();
            if (!scheme.equals("http") && !scheme.equals("https")) return false;
            return isPublicHost(uri.getHost());
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** true ถ้าทุก IP ที่ host resolve ได้เป็น IP สาธารณะ */
    public static boolean isPublicHost(String host) {
        if (host == null || host.isEmpty()) return false;
        String h = host.startsWith("[") && host.endsWith("]") ? host.substring(1, host.length() - 1) : host;
        String lower = h.toLowerCase();
        if (lower.equals("localhost") || lower.endsWith(".localhost") || lower.endsWith(".local")
                || lower.endsWith(".internal")) {
            return false;
        }
        try {
            InetAddress[] addresses = InetAddress.getAllByName(h);
            if (addresses.length == 0) return false;
            for (InetAddress address : addresses) {
                if (!isPublicAddress(address)) return false;
            }
            return true;
        } catch (UnknownHostException e) {
            return false;
        }
    }

    public static boolean isPublicAddress(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return false;
        }
        byte[] b = address.getAddress();
        if (address instanceof Inet4Address) {
            int first = b[0] & 0xff;
            int second = b[1] & 0xff;
            if (first == 0) return false;                                    // 0.0.0.0/8
            if (first == 100 && second >= 64 && second <= 127) return false; // 100.64.0.0/10 (CGNAT)
            if (first == 192 && second == 0 && (b[2] & 0xff) == 0) return false; // 192.0.0.0/24
            if (first == 198 && (second == 18 || second == 19)) return false;    // 198.18.0.0/15
            if (first >= 240) return false;                                  // 240.0.0.0/4 + broadcast
            return true;
        }
        if (address instanceof Inet6Address) {
            int first = b[0] & 0xff;
            if ((first & 0xfe) == 0xfc) return false; // fc00::/7 (unique local)
            // IPv4-mapped (::ffff:a.b.c.d) → ตรวจตาม IPv4
            boolean mapped = true;
            for (int i = 0; i < 10; i++) {
                if (b[i] != 0) { mapped = false; break; }
            }
            if (mapped && (b[10] & 0xff) == 0xff && (b[11] & 0xff) == 0xff) {
                try {
                    return isPublicAddress(InetAddress.getByAddress(new byte[]{b[12], b[13], b[14], b[15]}));
                } catch (UnknownHostException e) {
                    return false;
                }
            }
            return true;
        }
        return false;
    }
}
