package com.anqu.ssh;

import org.junit.Test;
import static org.junit.Assert.*;

public class HistorySearchTest {
    @Test public void findsEveryOccurrenceIncludingNonAscii() {
        String[] lines = {"登录 OK ok", "ok", "登录"};
        assertEquals(3, HistorySearch.matches(lines, "ok", false).size());
        assertEquals(2, HistorySearch.matches(lines, "ok", true).size());
        assertEquals(2, HistorySearch.matches(lines, "登录", true).get(1).row());
        assertTrue(HistorySearch.matches(lines, "", false).isEmpty());
    }
}
