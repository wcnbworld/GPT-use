package com.requiem.pet;
import org.json.*;
import java.nio.*;
import java.nio.charset.*;
import java.time.Instant;
import java.util.*;
/** Stable source identity and a source-only clock preserve local edits/deletions on repeat imports. */
final class DriveMarkdown {
    static final String READ_SCOPE="https://www.googleapis.com/auth/drive.readonly";
    static final int MAX_FILE_BYTES=2*1024*1024,MAX_FOLDERS=100,MAX_DEPTH=8,MAX_ENTRIES=5000;
    static boolean markdown(String name){return name!=null&&name.toLowerCase(Locale.ROOT).endsWith(".md");}
    static String identity(String file){return UUID.nameUUIDFromBytes(("requiem-drive-markdown:"+NoteFolder.id(file)).getBytes(StandardCharsets.UTF_8)).toString();}
    static long time(String value){try{return Instant.parse(value).toEpochMilli();}catch(Exception invalid){throw new IllegalArgumentException("Markdown 文件时间无效，未导入");}}
    static long version(JSONObject metadata){long revision=metadata.optLong("version");if(revision<1||revision>1000000000000L)throw new IllegalArgumentException("Drive 文件版本无效或超出支持范围，未导入");return revision;}
    private static String body(JSONObject file,byte[] bytes)throws Exception{
        String name=file.getString("name");if(!markdown(name))throw new IllegalArgumentException("仅自动导入 .md 文件");
        if(bytes.length>MAX_FILE_BYTES)throw new IllegalArgumentException("Markdown 文件超过2 MiB："+name);
        String text;try{text=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();}catch(CharacterCodingException invalid){throw new IllegalArgumentException("Markdown 不是有效 UTF-8："+name+"；请转换编码后重试");}
        String checksum=file.optString("md5Checksum");if(!checksum.isEmpty()){StringBuilder actual=new StringBuilder();for(byte b:java.security.MessageDigest.getInstance("MD5").digest(bytes))actual.append(String.format(Locale.ROOT,"%02x",b&255));if(!checksum.equalsIgnoreCase(actual.toString()))throw new IllegalArgumentException("Markdown 在读取期间发生变化："+name+"；请重试");}
        if(text.startsWith("\uFEFF"))text=text.substring(1);
        text=text.replace("\r\n","\n").replace('\r','\n');
        // A filename title is only added when the document does not already open with a Markdown heading.
        if(!text.matches("(?s)^#{1,6}\\s+.*"))text=name.substring(0,name.length()-3)+(text.isEmpty()?"":"\n"+text);
        if(text.trim().isEmpty())text=name;
        return text;
    }
    static JSONObject note(JSONObject file,String folder,byte[] bytes)throws Exception{
        JSONArray parts=notes(file,folder,bytes,new JSONArray());if(parts.length()!=1)throw new IllegalArgumentException("长 Markdown 请通过分篇导入");return parts.getJSONObject(0);
    }
    static String partId(String file,int index){return index==0?identity(file):UUID.nameUUIDFromBytes(("requiem-drive-markdown-part:"+NoteFolder.id(file)+":"+index).getBytes(StandardCharsets.UTF_8)).toString();}
    static JSONArray notes(JSONObject file,String folder,byte[] bytes,JSONArray previous)throws Exception{
        String text=body(file,bytes),source=file.getString("id"),device="drive-md-"+identity(source);
        java.util.List<String> chunks=new java.util.ArrayList<>();String title=file.getString("name");title=title.substring(0,title.length()-3);
        if(title.length()>120){int end=120;if(Character.isHighSurrogate(title.charAt(end-1)))end--;title=title.substring(0,end);}
        boolean split=text.length()>NoteProtocol.MAX_TEXT;int capacity=split?NoteProtocol.MAX_TEXT-title.length()-"（第500/500篇）\n".length():NoteProtocol.MAX_TEXT;
        for(int start=0;start<text.length();){int end=Math.min(text.length(),start+capacity);if(end<text.length()){int newline=text.lastIndexOf('\n',end-1);if(newline>=start+capacity*3/4)end=newline+1;if(Character.isHighSurrogate(text.charAt(end-1)))end--;}chunks.add(text.substring(start,end));start=end;}
        if(chunks.size()>NoteProtocol.MAX_NOTES)throw new IllegalArgumentException("长 Markdown 分篇超过500篇，请拆分文件夹后重试");
        JSONArray result=new JSONArray();
        long modified=time(file.getString("modifiedTime")),created=time(file.getString("createdTime"));
        long revision=version(file);if(created<1||modified<1)throw new IllegalArgumentException("Markdown 文件时间无效");
        for(int i=0;i<chunks.size();i++){
            String content=(split?title+"（第"+(i+1)+"/"+chunks.size()+"篇）\n":"")+chunks.get(i);
            result.put(NoteProtocol.note(JsonData.object("id",partId(source,i),"text",content,"folder",NoteProtocol.folder(folder),"tags",new JSONArray(),"pinned",false,"created",created,"updated",modified,"deleted",false,"clock",JsonData.object(device,revision))));
        }
        // Retire original trailing parts when a source is shortened; edited copies still merge safely.
        java.util.Set<String> retired=new java.util.HashSet<>();for(int i=chunks.size();i<NoteProtocol.MAX_NOTES;i++)retired.add(partId(source,i));
        for(int i=0;i<previous.length();i++){JSONObject old=previous.getJSONObject(i);if(!retired.contains(old.optString("id"))||!old.optJSONObject("clock").has(device))continue;
            result.put(NoteProtocol.note(JsonData.object("id",old.getString("id"),"text","","folder",NoteProtocol.folder(folder),"tags",new JSONArray(),"pinned",false,"created",created,"updated",modified,"deleted",true,"clock",JsonData.object(device,revision))));
        }
        return result;
    }
}
