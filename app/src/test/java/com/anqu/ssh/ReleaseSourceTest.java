package com.anqu.ssh;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import static org.junit.Assert.*;

public class ReleaseSourceTest {
    private static ReleaseSource.Reply reply(int status, String data) {
        return new ReleaseSource.Reply(status, data, "", 0, 800000);
    }

    @Test public void publishedManifestWorksWithoutApi() throws Exception {
        ReleaseSource source = new ReleaseSource((url, head) -> {
            assertEquals(ReleaseSource.MANIFEST, url);
            return reply(200, "{\"tag\":\"v0.8.3\",\"apk\":\"qizhou-v0.8.3.apk\",\"size\":1024,\"sha256\":\""
                + "0".repeat(64) + "\",\"notes\":\"更新\"}");
        }, 0);
        assertEquals("v0.8.3", source.latest("0.8.2", 1000).tag());
    }

    @Test public void blockedApiFallsBackAndRespectsCooldown() throws Exception {
        for (int code : new int[]{403, 429}) {
            AtomicInteger requests = new AtomicInteger();
            ReleaseSource source = new ReleaseSource((url, head) -> {
                if (url.equals(ReleaseSource.MANIFEST)) return reply(404, "");
                if (url.equals(ReleaseSource.API)) {
                    requests.incrementAndGet();
                    return reply(code, "");
                }
                if (url.equals(ReleaseSource.LATEST))
                    return new ReleaseSource.Reply(302, "", ReleaseSource.TAG + "v0.8.3", 0, 0);
                assertTrue(head);
                return new ReleaseSource.Reply(200, "", "", 7654321, 0);
            }, 0);
            assertEquals(7654321, source.latest("0.8.2", 1000).length());
            assertEquals("v0.8.3", source.latest("0.8.3", 2000).tag());
            assertEquals(1, requests.get());
        }
    }

    @Test public void incompleteOrUntrustedResponsesNeverReportSuccess() {
        for (String redirect : new String[]{"https://example.org/releases/tag/v1.0.0", ReleaseSource.TAG + "v0.9.0"}) {
            ReleaseSource source = new ReleaseSource((url, head) -> {
                if (url.equals(ReleaseSource.LATEST)) return new ReleaseSource.Reply(302, "", redirect, 0, 0);
                if (head) return reply(404, "");
                return reply(200, "{}");
            }, 0);
            assertThrows(IOException.class, () -> source.latest("0.8.2", 0));
        }
    }

    @Test public void apiRequiresMatchingArtifacts() throws Exception {
        String api = "{\"tag_name\":\"v0.8.2\",\"assets\":[{\"state\":\"uploaded\",\"name\":\"qizhou-v0.8.2.apk\",\"size\":123},"
            + "{\"state\":\"uploaded\",\"name\":\"qizhou-v0.8.2.apk.sha256\"}]}";
        ReleaseSource source = new ReleaseSource((url, head) -> url.equals(ReleaseSource.API) ? reply(200, api) : reply(404, ""), 0);
        assertEquals(123, source.latest("0.8.1", 0).length());
        assertEquals("v0.8.2", source.latest("0.8.2", 0).tag());
    }

    private static ReleaseSource.Reply oldManifest() {
        return reply(200, "{\"tag\":\"v0.9.0\",\"apk\":\"qizhou-v0.9.0.apk\",\"size\":1024,\"sha256\":\""
            + "0".repeat(64) + "\"}");
    }

    @Test public void staleManifestDoesNotHidePatchRelease() throws Exception {
        ReleaseSource source = new ReleaseSource((url, head) -> {
            if (url.equals(ReleaseSource.MANIFEST)) return oldManifest();
            if (url.equals(ReleaseSource.API)) return reply(200, "{\"tag_name\":\"v0.9.1\",\"assets\":["
                + "{\"state\":\"uploaded\",\"name\":\"qizhou-v0.9.1.apk\",\"size\":123},"
                + "{\"state\":\"uploaded\",\"name\":\"qizhou-v0.9.1.apk.sha256\"}]}");
            throw new AssertionError(url);
        }, 0);
        assertEquals("v0.9.1", source.latest("0.9.0", 0).tag());
    }

    @Test public void staleManifestDuringCooldownUsesReleasePage() throws Exception {
        ReleaseSource source = new ReleaseSource((url, head) -> {
            if (url.equals(ReleaseSource.MANIFEST)) return oldManifest();
            if (url.equals(ReleaseSource.LATEST))
                return new ReleaseSource.Reply(302, "", ReleaseSource.TAG + "v0.9.1", 0, 0);
            assertTrue(head);
            return new ReleaseSource.Reply(200, "", "", 123, 0);
        }, 5000);
        assertEquals("v0.9.1", source.latest("0.9.0", 0).tag());
    }

    @Test public void validManifestIsEnoughWhenOtherSourcesFail() throws Exception {
        ReleaseSource source = new ReleaseSource((url, head) ->
            url.equals(ReleaseSource.MANIFEST) ? oldManifest() : reply(503, ""), 0);
        assertEquals("v0.9.0", source.latest("0.9.0", 0).tag());
    }

    @Test public void allSourcesUnavailableIsNotCurrent() {
        ReleaseSource source = new ReleaseSource((url, head) -> reply(503, ""), 0);
        assertThrows(IOException.class, () -> source.latest("0.9.0", 0));
    }
}
