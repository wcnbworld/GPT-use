package com.requiem.pet;
import org.junit.Test;
import org.json.*;
import static org.junit.Assert.*;
public class PurchaseConsolidationTest {
    static final long NOW=1791878400000L;
    JSONObject row(String id,String store,String product,String source){return JsonData.object("id",id,"text","已购买：店家「"+store+"」；商品「"+product+"」","source",source,"category","other","updatedAt",NOW);}
    MemoryBook memory(JSONObject...rows){JSONArray items=new JSONArray();for(JSONObject row:rows)items.put(row);return new MemoryBook(JsonData.object("items",items).toString());}
    PurchaseObservation paid(String store,String product){return PurchaseObservation.parse(JsonData.object("confirmed",true,"current",true,"status","payment_success","evidence","支付成功","merchant",store,"products",new JSONArray().put(product)));}
    @Test public void OldDuplicatesCollapseAndFuturePurchasesKeepTheSurvivingId()throws Exception{
        MemoryBook memory=memory(row("a","山间咖啡","冰美式","purchase"),row("b","山间 咖啡","冰美式。","purchase"));
        PurchaseBook book=new PurchaseBook("{}");assertEquals(1,book.consolidate(memory));
        assertEquals(1,memory.snapshot().getJSONArray("items").length());assertEquals("a",memory.snapshot().getJSONArray("items").getJSONObject(0).getString("id"));
        assertEquals(1,book.observe(paid("山间咖啡","冰美式"),memory,memory.revision(),NOW+86400000));
        assertEquals(1,memory.snapshot().getJSONArray("items").length());assertEquals("a",memory.snapshot().getJSONArray("items").getJSONObject(0).getString("id"));
        assertEquals(2,memory.snapshot().getJSONArray("items").getJSONObject(0).getInt("purchaseCount"));
        long revision=memory.revision();assertEquals(0,book.consolidate(memory));assertEquals(revision,memory.revision());
    }
    @Test public void DuplicateCounterUsesMaximumAndDistinctDaysAreMerged()throws Exception{
        MemoryBook memory=memory(row("a","店家","商品","purchase"),row("b","店家","商品。","purchase"));
        JSONArray records=new JSONArray().put(JsonData.object("memoryId","a","merchant","店家","product","商品","count",3,"days",new JSONArray().put("2026-10-11").put("2026-10-11")))
            .put(JsonData.object("memoryId","b","merchant","店家","product","商品。","count",2,"days",new JSONArray().put("2026-10-12").put("2026-10-13")));
        PurchaseBook book=new PurchaseBook(JsonData.object("records",records).toString());book.consolidate(memory);
        JSONObject item=memory.snapshot().getJSONArray("items").getJSONObject(0);
        assertEquals(3,item.getInt("purchaseCount"));assertEquals(3,item.getInt("purchaseDays"));assertEquals("preference",item.getString("category"));
        book=new PurchaseBook(book.serialize());assertEquals(0,book.consolidate(memory));
    }
    @Test public void SpecsFlavorsBranchesAndUserEditedRecordsStaySeparate()throws Exception{
        MemoryBook memory=memory(row("a","咖啡店A","咖啡4.5ml","purchase"),row("b","咖啡店A","咖啡45ml","purchase"),
            row("c","咖啡店B","咖啡4.5ml","purchase"),row("d","咖啡店A","咖啡4.5ml","manual"),row("e","咖啡店A","咖啡大杯","purchase"),row("f","咖啡店A","咖啡小杯","purchase"));
        assertEquals(0,new PurchaseBook("{}").consolidate(memory));assertEquals(6,memory.snapshot().getJSONArray("items").length());
        assertEquals("manual",memory.snapshot().getJSONArray("items").getJSONObject(3).getString("source"));
    }
    @Test public void RecoveredTendencyDoesNotDowngradeOrReviveDeletedMemories()throws Exception{
        JSONObject row=row("a","咖啡店","冰美式","purchase");row.put("text","重复购买倾向：店家「咖啡店」；商品「冰美式」（不代表口味喜好）").put("category","preference");
        MemoryBook memory=memory(row);PurchaseBook book=new PurchaseBook("{}");book.consolidate(memory);
        book.observe(paid("咖啡店","冰美式"),memory,memory.revision(),NOW+86400000);
        assertEquals("preference",memory.snapshot().getJSONArray("items").getJSONObject(0).getString("category"));
        memory.delete("a");book.consolidate(memory);assertEquals(0,memory.snapshot().getJSONArray("items").length());assertFalse(book.serialize().contains("咖啡店"));
    }
    @Test public void DistinctDatesProvideOnlyAConservativeMinimumCount()throws Exception{
        JSONArray records=new JSONArray().put(JsonData.object("memoryId","a","merchant","店家","product","商品","count",1,"days",new JSONArray().put("2026-10-11")))
            .put(JsonData.object("memoryId","b","merchant","店家","product","商品。","count",1,"days",new JSONArray().put("2026-10-12").put("2026-10-13")));
        MemoryBook memory=memory(row("a","店家","商品","purchase"),row("b","店家","商品。","purchase"));
        new PurchaseBook(JsonData.object("records",records).toString()).consolidate(memory);
        assertEquals(3,memory.snapshot().getJSONArray("items").getJSONObject(0).getInt("purchaseCount"));
    }
    @Test public void DuplicateDayStringsDoNotCreatePurchaseTendency()throws Exception{
        JSONObject record=JsonData.object("memoryId","a","merchant","咖啡店","product","冰美式","count",3,"days",new JSONArray().put("2026-10-13").put("2026-10-13").put("2026-10-13"));
        MemoryBook memory=memory(row("a","咖啡店","冰美式","purchase"));PurchaseBook book=new PurchaseBook(JsonData.object("records",new JSONArray().put(record)).toString());book.consolidate(memory);
        assertEquals("other",memory.snapshot().getJSONArray("items").getJSONObject(0).getString("category"));assertEquals(1,memory.snapshot().getJSONArray("items").getJSONObject(0).getInt("purchaseDays"));
    }
}
