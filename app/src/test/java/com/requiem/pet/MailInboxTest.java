package com.requiem.pet;

import org.junit.Test;
import java.io.*;
import java.nio.charset.StandardCharsets;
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
}
