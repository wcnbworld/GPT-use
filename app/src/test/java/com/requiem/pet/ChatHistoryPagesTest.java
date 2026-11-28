package com.requiem.pet;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.*;

public class ChatHistoryPagesTest {
    @Test public void joiningOlderAndRecentPagesKeepsOrderAndDeduplicatesStableIds() throws Exception {
        JSONArray earlier=new JSONArray().put(row("a",1)).put(row("b",2));
        JSONArray later=new JSONArray().put(row("b",2)).put(row("c",3));
        JSONArray shown=ChatHistoryPages.merge(earlier,later);
        assertEquals(3,shown.length());
        assertEquals("a",ChatHistoryPages.firstArchivedId(shown));
        assertEquals("b",shown.getJSONObject(1).getString("sync_id"));
        assertEquals("c",shown.getJSONObject(2).getString("sync_id"));
        shown=ChatHistoryPages.merge(shown,new JSONArray().put(row("d",4)));
        assertEquals(4,shown.length());
        assertEquals("a",ChatHistoryPages.firstArchivedId(shown));
    }

    @Test public void memoryOnlyMessagesCannotAnchorAnArchivePage() throws Exception {
        JSONArray rows=new JSONArray().put(new JSONObject().put("sync_id","unarchived")).put(row("archived",5));
        assertEquals("archived",ChatHistoryPages.firstArchivedId(rows));
    }

    private JSONObject row(String id,long localId)throws Exception {
        return new JSONObject().put("sync_id",id).put("id",localId);
    }
}
