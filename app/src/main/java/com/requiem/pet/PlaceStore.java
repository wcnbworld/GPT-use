package com.requiem.pet;
import android.content.Context;
import android.content.SharedPreferences;
/** No cloud/export/model integration. Legacy single point migrates in the same atomic commit. */
final class PlaceStore {
    static synchronized PlaceBook load(Context c){
        SharedPreferences p=DepartureService.prefs(c);if(p.contains("places")){String saved=p.getString("places",null);if(saved==null||saved.trim().isEmpty())throw new IllegalArgumentException("已保存地点读取失败，原数据保留");return new PlaceBook(saved);}
        if(!p.contains("homeLat")&&!p.contains("homeLon"))return new PlaceBook("");
        try{PlaceBook migrated=PlaceBook.legacy(Double.parseDouble(p.getString("homeLat","")),Double.parseDouble(p.getString("homeLon","")));if(!p.edit().putString("places",migrated.encoded()).remove("homeLat").remove("homeLon").commit())throw new IllegalArgumentException();return migrated;}
        catch(Exception invalid){throw new IllegalArgumentException("旧版常驻地点迁移失败，原数据保留，请稍后重试");}
    }
    private static void save(Context c,PlaceBook book){if(!DepartureService.prefs(c).edit().putString("places",book.encoded()).remove("captureToken").commit())throw new IllegalArgumentException("地点保存失败，原数据保留");}
    static synchronized String add(Context c,String name,double lat,double lon,double accuracy,long expected){PlaceBook book=load(c);String id=book.add(name,lat,lon,accuracy,System.currentTimeMillis(),expected);save(c,book);return id;}
    static synchronized void rename(Context c,String id,String name){PlaceBook book=load(c);book.rename(id,name,System.currentTimeMillis());save(c,book);}
    static synchronized int delete(Context c,String id){PlaceBook book=load(c);book.delete(id);save(c,book);return book.size();}
    static synchronized void clear(Context c){PlaceBook previous;try{previous=load(c);}catch(IllegalArgumentException invalid){previous=new PlaceBook("");}String raw=JsonData.object("version",1,"revision",previous.revision()+1,"places",new org.json.JSONArray()).toString();if(!DepartureService.prefs(c).edit().putString("places",raw).remove("captureToken").remove("homeLat").remove("homeLon").remove("lastAt").commit())throw new IllegalArgumentException("删除地点失败，请重试");}
}
