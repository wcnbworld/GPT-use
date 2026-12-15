package com.requiem.pet;

import org.junit.Test;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import static org.junit.Assert.*;

public class MailInboxTest {
    private MailInbox.Cursor check(String response, ByteArrayOutputStream sent, long validity, long next) throws IOException {
        return MailInbox.read(new ByteArrayInputStream(response.getBytes(StandardCharsets.US_ASCII)),
            sent,"test@example.com","test-authorization",validity,next);
    }

    private static final String INBOX = "* OK Server ready\r\na1 OK Authenticated\r\n"
        + "* 20 EXISTS\r\n* OK [UIDVALIDITY 41] UIDs valid\r\n* OK [UIDNEXT 150] Predicted next UID\r\na2 OK [READ-ONLY] Ready\r\n";

    @Test public void firstConnectionAndMailboxResetDoNotNotifyOldMail() throws Exception {
        for (long validity : new long[]{0,42}) {
            ByteArrayOutputStream sent = new ByteArrayOutputStream();
            assertEquals(new MailInbox.Cursor(41,150,0),check(INBOX,sent,validity,120));
            String commands = sent.toString("US-ASCII");
            assertTrue(commands.contains("EXAMINE INBOX"));
            assertFalse(commands.contains("UID SEARCH"));
        }
    }

    @Test public void countsOnlyReturnedUidsInsideTheNewRange() throws Exception {
        ByteArrayOutputStream sent = new ByteArrayOutputStream();
        assertEquals(new MailInbox.Cursor(41,150,2),
            check(INBOX+"* SEARCH 120 120 148 150\r\na3 OK Search completed\r\n",sent,41,120));
        assertTrue(sent.toString("US-ASCII").contains("UID SEARCH UID 120:149"));
    }

    @Test public void emptySearchAdvancesCursorButIncompleteSearchFails() throws Exception {
        assertEquals(new MailInbox.Cursor(41,150,0),
            check(INBOX+"* SEARCH\r\na3 OK Search completed\r\n",new ByteArrayOutputStream(),41,120));
        for (String response : new String[]{"a3 OK No result\r\n","* SEARCH 123\r\na3 NO Failed\r\n"}) {
            try { check(INBOX+response,new ByteArrayOutputStream(),41,120); fail(); }
            catch (IOException expected) {}
        }
    }

    @Test public void readWithPreviewsDecodesUtf8SubjectSenderAndMultipartBody() throws Exception {
        String fromB64 = Base64.getEncoder().encodeToString("张三".getBytes(StandardCharsets.UTF_8));
        String subjB64 = Base64.getEncoder().encodeToString("会议时间调整通知".getBytes(StandardCharsets.UTF_8));
        String bodyB64 = Base64.getEncoder().encodeToString("明天上午10点的会改到下午2点，请提前到3楼会议室。".getBytes(StandardCharsets.UTF_8));
        String header = "From: =?UTF-8?B?" + fromB64 + "?= <zhang@example.com>\r\n"
            + "Subject: =?UTF-8?B?" + subjB64 + "?=\r\n"
            + "Content-Type: multipart/alternative; boundary=\"bnd123\"\r\n\r\n";
        String body = "--bnd123\r\n"
            + "Content-Type: text/plain; charset=utf-8\r\n"
            + "Content-Transfer-Encoding: base64\r\n\r\n"
            + bodyB64 + "\r\n"
            + "--bnd123--\r\n";
        String fetchResp = "* 20 FETCH (UID 148 BODY[HEADER.FIELDS (FROM SUBJECT CONTENT-TYPE CONTENT-TRANSFER-ENCODING)] {" + header.length() + "}\r\n"
            + header
            + " BODY[TEXT]<0> {" + body.length() + "}\r\n"
            + body
            + ")\r\nf1 OK Fetch completed\r\n";
        String full = INBOX + "* SEARCH 148\r\na3 OK Search completed\r\n" + fetchResp;
        ByteArrayOutputStream sent = new ByteArrayOutputStream();
        MailInbox.CheckResult res = MailInbox.readWithPreviews(
            new ByteArrayInputStream(full.getBytes(StandardCharsets.ISO_8859_1)),
            sent, "test@example.com", "test-authorization", 41, 120);
        assertEquals(new MailInbox.Cursor(41, 150, 1), res.cursor());
        assertEquals(1, res.previews().size());
        MailInbox.Preview p = res.previews().get(0);
        assertEquals("张三", p.from());
        assertEquals("会议时间调整通知", p.subject());
        assertTrue(p.snippet().contains("下午2点"));
    }

    @Test public void htmlBodyFallbackStripsTagsAndEntities() {
        byte[] html = "<html><head><style>body{color:red}</style></head><body><div>您好&nbsp;您的快递已到达<b>菜鸟驿站</b>！</div></body></html>"
            .getBytes(StandardCharsets.UTF_8);
        String snippet = MailInbox.extractSnippet(html, "text/html; charset=utf-8", "8bit");
        assertEquals("您好 您的快递已到达 菜鸟驿站 ！", snippet);
    }

    @Test public void idleWaitDetectsNewMailImmediatelyAndSendsDone() throws Exception {
        String resp = INBOX + "+ idling\r\n* 21 EXISTS\r\n";
        ByteArrayOutputStream sent = new ByteArrayOutputStream();
        MailInbox.IdleOutcome outcome = MailInbox.idleWaitStream(
            new ByteArrayInputStream(resp.getBytes(StandardCharsets.US_ASCII)),
            sent, "test@example.com", "test-authorization", null, null);
        assertEquals(MailInbox.IdleOutcome.NEW_MAIL, outcome);
        String cmds = sent.toString("US-ASCII");
        assertTrue(cmds.contains("a3 IDLE\r\n"));
        assertTrue(cmds.contains("DONE\r\n"));
    }

    @Test public void idleWaitReportsUnsupportedWhenServerRejectsIdle() throws Exception {
        String resp = INBOX + "a3 BAD IDLE not supported\r\n";
        MailInbox.IdleOutcome outcome = MailInbox.idleWaitStream(
            new ByteArrayInputStream(resp.getBytes(StandardCharsets.US_ASCII)),
            new ByteArrayOutputStream(), "test@example.com", "test-authorization", null, null);
        assertEquals(MailInbox.IdleOutcome.UNSUPPORTED, outcome);
    }
}
