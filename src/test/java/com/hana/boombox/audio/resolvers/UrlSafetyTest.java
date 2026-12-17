package com.hana.boombox.audio.resolvers;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UrlSafetyTest {

    @Test
    void blocksLoopbackAndPrivateAddresses() {
        assertFalse(UrlSafety.isSafePublicUrl("http://127.0.0.1:8080/x.mp3"));
        assertFalse(UrlSafety.isSafePublicUrl("http://localhost/x.mp3"));
        assertFalse(UrlSafety.isSafePublicUrl("http://10.0.0.5/x.mp3"));
        assertFalse(UrlSafety.isSafePublicUrl("http://192.168.1.10/x.mp3"));
        assertFalse(UrlSafety.isSafePublicUrl("http://172.16.0.1/x.mp3"));
        assertFalse(UrlSafety.isSafePublicUrl("http://169.254.169.254/latest/meta-data"));
        assertFalse(UrlSafety.isSafePublicUrl("http://100.64.0.1/x.mp3"));
        assertFalse(UrlSafety.isSafePublicUrl("http://0.0.0.0/x.mp3"));
        assertFalse(UrlSafety.isSafePublicUrl("http://[::1]/x.mp3"));
        assertFalse(UrlSafety.isSafePublicUrl("http://[fd00::1]/x.mp3"));
        assertFalse(UrlSafety.isSafePublicUrl("http://[::ffff:127.0.0.1]/x.mp3"));
    }

    @Test
    void blocksNonHttpSchemes() {
        assertFalse(UrlSafety.isSafePublicUrl("file:///etc/passwd"));
        assertFalse(UrlSafety.isSafePublicUrl("ftp://8.8.8.8/x.mp3"));
        assertFalse(UrlSafety.isSafePublicUrl("not a url"));
        assertFalse(UrlSafety.isSafePublicUrl(null));
    }

    @Test
    void allowsPublicIpLiterals() {
        assertTrue(UrlSafety.isSafePublicUrl("https://8.8.8.8/x.mp3"));
        assertTrue(UrlSafety.isSafePublicUrl("http://1.1.1.1:8080/stream"));
        assertTrue(UrlSafety.isSafePublicUrl("http://[2606:4700:4700::1111]/x.mp3"));
    }
}
