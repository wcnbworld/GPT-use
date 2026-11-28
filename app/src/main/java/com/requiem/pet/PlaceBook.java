package com.requiem.pet;
import org.json.*;
import java.util.*;
/** Local-only named WGS84 locations, with strict validation and revision-checked collection. */
final class PlaceBook {
    static final int LIMIT=20;
    private final List<JSONObject> places=new ArrayList<>();private long revision;
    PlaceBook(String saved){
        if(saved==null||saved.isEmpty())return;
        try{
            JSONObject root=new JSONObject(saved);if(root.getInt("version")!=1)throw new IllegalArgumentException();revision=root.getLong("revision");if(revision<0||revision>1000000000000L)throw new IllegalArgumentException();JSONArray rows=root.getJSONArray("places");if(rows.length()>LIMIT)throw new IllegalArgumentException();Set<String> ids=new HashSet<>(),names=new HashSet<>();
            for(int i=0;i<rows.length();i++){JSONObject row=rows.getJSONObject(i);String id=row.getString("id"),name=name(row.getString("name"));if(!id.matches("[a-f0-9-]{36}")||!ids.add(id)||!names.add(name))throw new IllegalArgumentException();double lat=row.getDouble("latitude"),lon=row.getDouble("longitude");coordinates(lat,lon);long created=row.getLong("createdAt"),updated=row.getLong("updatedAt");if(created<0||updated<created)throw new IllegalArgumentException();Object precision=row.opt("accuracyMeters");if(precision!=null&&precision!=JSONObject.NULL&&(!(precision instanceof Number)||!Double.isFinite(((Number)precision).doubleValue())||((Number)precision).doubleValue()<0||((Number)precision).doubleValue()>100000))throw new IllegalArgumentException();places.add(JsonData.object("id",id,"name",name,"latitude",lat,"longitude",lon,"createdAt",created,"updatedAt",updated,"accuracyMeters",precision==null?JSONObject.NULL:precision));}
        }catch(Exception invalid){throw new IllegalArgumentException("已保存地点读取失败，原数据保留，请勿重复添加，请反馈此错误排查");}
    }
    static String name(String raw){String text=raw==null?"":raw.trim();if(text.isEmpty()||text.codePointCount(0,text.length())>30||text.codePoints().anyMatch(Character::isISOControl))throw new IllegalArgumentException("地点名称需为1–30字，不能包含换行");return text;}
    static void coordinates(double lat,double lon){if(!Double.isFinite(lat)||!Double.isFinite(lon)||Math.abs(lat)>90||Math.abs(lon)>180)throw new IllegalArgumentException("地点坐标无效，未保存");}
    long revision(){return revision;}int size(){return places.size();}
    String nextName(){for(int i=1;i<=LIMIT+1;i++){String candidate="常驻地点"+i;if(!hasName(candidate,""))return candidate;}throw new IllegalArgumentException("地点数量已满");}
    String prepareName(String raw){if(size()>=LIMIT)throw new IllegalArgumentException("最多保存20个常驻地点，请先删除不需要的地点");String value=raw==null||raw.trim().isEmpty()?nextName():name(raw);if(hasName(value,""))throw new IllegalArgumentException("已有同名地点，请换一个名称");return value;}
    private boolean hasName(String name,String except){for(JSONObject row:places)if(!row.optString("id").equals(except)&&row.optString("name").equals(name))return true;return false;}
    String add(String raw,double lat,double lon,Double accuracy,long now,long expected){
        if(expected!=revision)throw new IllegalArgumentException("定位期间地点列表已变化，未新增，请重试");String name=prepareName(raw);coordinates(lat,lon);if(now<0||accuracy!=null&&(!Double.isFinite(accuracy)||accuracy<0||accuracy>100000))throw new IllegalArgumentException("地点时间或精度无效");String id=UUID.randomUUID().toString();places.add(JsonData.object("id",id,"name",name,"latitude",lat,"longitude",lon,"accuracyMeters",accuracy==null?JSONObject.NULL:accuracy,"createdAt",now,"updatedAt",now));revision++;return id;
    }
    void rename(String id,String raw,long now){JSONObject row=find(id);String name=name(raw);if(hasName(name,id))throw new IllegalArgumentException("已有同名地点，请换一个名称");if(name.equals(row.optString("name")))return;try{row.put("name",name).put("updatedAt",Math.max(row.optLong("updatedAt"),now));revision++;}catch(JSONException e){throw new IllegalArgumentException("地点名称保存失败");}}
    void delete(String id){JSONObject row=find(id);places.remove(row);revision++;}
    JSONObject find(String id){for(JSONObject row:places)if(row.optString("id").equals(id))return row;throw new IllegalArgumentException("此地点已删除，请刷新列表");}
    JSONArray rows(){JSONArray rows=new JSONArray();for(JSONObject row:places)rows.put(NoteProtocol.copy(row));return rows;}
    String encoded(){return JsonData.object("version",1,"revision",revision,"places",rows()).toString();}
    double nearest(double lat,double lon){coordinates(lat,lon);double best=Double.POSITIVE_INFINITY;for(JSONObject row:places)best=Math.min(best,distance(lat,lon,row.optDouble("latitude"),row.optDouble("longitude")));return best;}
    static double distance(double a,double b,double c,double d){double p=Math.toRadians(c-a),q=Math.toRadians(d-b);double h=Math.sin(p/2)*Math.sin(p/2)+Math.cos(Math.toRadians(a))*Math.cos(Math.toRadians(c))*Math.sin(q/2)*Math.sin(q/2);return 6371000*2*Math.asin(Math.sqrt(Math.max(0,Math.min(1,h))));}
    static PlaceBook legacy(double lat,double lon){PlaceBook book=new PlaceBook("");book.add("原常驻地点",lat,lon,null,0,0);return book;}
}
