package com.requiem.pet;
import org.json.*;
/** Only a single explicitly picked writable folder can be a notebook destination. */
final class NoteFolder {
    static final String SCOPE="https://www.googleapis.com/auth/drive.file",MIME="application/vnd.google-apps.folder";
    static String id(String value){if(value==null||!value.matches("[a-zA-Z0-9_-]{1,200}"))throw new IllegalArgumentException("请选择一个有效的Google Drive文件夹");return value;}
    static String picked(String values){if(values==null||values.contains(","))throw new IllegalArgumentException("请只选择一个文件夹，原连接保留");return id(values.trim());}
    static JSONObject metadata(JSONObject value)throws JSONException{
        String id=id(value.getString("id"));if(value.optBoolean("trashed")||!MIME.equals(value.optString("mimeType")))throw new IllegalArgumentException("选择的不是可用文件夹，原连接保留");
        JSONObject capabilities=value.optJSONObject("capabilities");if(capabilities==null||!capabilities.optBoolean("canAddChildren"))throw new IllegalArgumentException("当前账号不能向该文件夹写入，请选择有编辑权限的文件夹");
        return JsonData.object("id",id,"name",value.optString("name","未命名文件夹"));
    }
    static String query(String folder){return "'"+id(folder)+"' in parents and trashed = false and appProperties has { key='kind' and value='"+NoteProtocol.FORMAT+"' }";}
}
