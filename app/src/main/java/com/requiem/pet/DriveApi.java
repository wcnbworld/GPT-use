package com.requiem.pet;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Drive v3 hidden backups and explicitly selected notebook folders; each snapshot is separate. */
final class DriveApi {
    static final String SCOPE="https://www.googleapis.com/auth/drive.appdata";
    static final String STORY_FORMAT="requiem-role-story-v1";
    static final String QUERY="trashed = false and appProperties has { key='kind' and value='requiem-backup-v1' }";
    interface Transport{Response request(String method,String url,String token,String type,byte[] body)throws IOException;}
    static final class Response{final int status;final byte[] body;final String location;Response(int status,byte[] body){this(status,body,null);}Response(int status,byte[] body,String location){this.status=status;this.body=body;this.location=location;}}
    static final class Failure extends IOException{final boolean expired;Failure(String message,boolean expired){super(message);this.expired=expired;}}
    private final Transport transport;private volatile HttpURLConnection connection;private volatile boolean cancelled;
    DriveApi(){transport=this::network;}
    DriveApi(Transport transport){this.transport=transport;}
    void reset(){cancelled=false;}
    void cancel(){cancelled=true;HttpURLConnection current=connection;if(current!=null)current.disconnect();}
    static String encoded(String text){try{return URLEncoder.encode(text,"UTF-8");}catch(Exception impossible){throw new IllegalStateException();}}
    JSONArray list(String token)throws Exception{return listKind(token,CloudProtocol.FORMAT);}
    JSONArray listNotes(String token)throws Exception{return listKind(token,NoteProtocol.FORMAT);}
    JSONArray listStories(String token)throws Exception{return listKind(token,STORY_FORMAT);}
    JSONObject noteFolder(String token,String id)throws Exception{
        id=NoteFolder.id(id);Response response=transport.request("GET","https://www.googleapis.com/drive/v3/files/"+id+"?supportsAllDrives=true&fields="+encoded("id,name,mimeType,trashed,capabilities(canAddChildren)"),token,null,null);check(response);return NoteFolder.metadata(new JSONObject(new String(response.body,StandardCharsets.UTF_8)));
    }
    JSONArray listNotes(String token,String folder)throws Exception{
        if(folder==null||folder.isEmpty())return listNotes(token);
        String url="https://www.googleapis.com/drive/v3/files?spaces=drive&supportsAllDrives=true&includeItemsFromAllDrives=true&q="+encoded(NoteFolder.query(folder))+"&orderBy="+encoded("createdTime desc")+"&pageSize=20&fields="+encoded("files(id,name,createdTime,size),nextPageToken");
        Response response=transport.request("GET",url,token,null,null);check(response);JSONArray rows=new JSONObject(new String(response.body,StandardCharsets.UTF_8)).getJSONArray("files"),safe=new JSONArray();
        for(int i=0;i<rows.length()&&i<20;i++){JSONObject row=rows.getJSONObject(i);if(row.optString("id").matches("[a-zA-Z0-9_-]{1,200}"))safe.put(JsonData.object("id",row.getString("id"),"name",row.optString("name"),"createdTime",row.optString("createdTime"),"size",row.optString("size")));}return safe;
    }
    /** Read only the selected tree; pagination and bounds prevent partial/truncated imports. */
    JSONObject markdownNotes(String token,String folder)throws Exception{return markdownNotes(token,folder,NoteProtocol.document(new JSONArray()));}
    JSONObject markdownNotes(String token,String folder,JSONObject previous)throws Exception{
        NoteFolder.id(folder);JSONArray notes=new JSONArray();java.util.ArrayDeque<String[]> pending=new java.util.ArrayDeque<>();
        pending.add(new String[]{folder,"","0","{}"});java.util.Set<String> visited=new java.util.HashSet<>();int entries=0,visibleNotes=0;
        while(!pending.isEmpty()){
            if(cancelled)throw new IOException("操作已取消");String[] current=pending.removeFirst();
            if(!visited.add(current[0]))continue;if(visited.size()>DriveMarkdown.MAX_FOLDERS)throw new IllegalArgumentException("笔记目录超过100个，请选择较小的文件夹");
            int depth=Integer.parseInt(current[2]);String page="";java.util.Set<String> pages=new java.util.HashSet<>();
            do{
                if(!pages.add(page))throw new IOException("Google返回重复分页，未导入不完整的笔记");
                String query="'"+NoteFolder.id(current[0])+"' in parents and trashed = false";
                String url="https://www.googleapis.com/drive/v3/files?spaces=drive&supportsAllDrives=true&includeItemsFromAllDrives=true&q="+encoded(query)+"&pageSize=100&fields="+encoded("files(id,name,mimeType,createdTime,modifiedTime,size,md5Checksum,version),nextPageToken,incompleteSearch")+(page.isEmpty()?"":"&pageToken="+encoded(page));
                Response response=transport.request("GET",url,token,null,null);check(response);JSONObject listing=new JSONObject(new String(response.body,StandardCharsets.UTF_8));
                if(listing.optBoolean("incompleteSearch"))throw new IOException("Google未返回完整目录，请重试");
                JSONArray rows=listing.getJSONArray("files");
                for(int i=0;i<rows.length();i++){
                    if(++entries>DriveMarkdown.MAX_ENTRIES)throw new IllegalArgumentException("目录文件超过5000项，请选择较小的文件夹");
                    JSONObject row=rows.getJSONObject(i);String mime=row.optString("mimeType"),name=row.optString("name");
                    if(NoteFolder.MIME.equals(mime)&&!name.startsWith(".")){
                        if(depth>=DriveMarkdown.MAX_DEPTH)throw new IllegalArgumentException("笔记子目录超过8层，请选择更内层的文件夹");
                        JSONObject pathClock=new JSONObject(current[3]);pathClock.put("drive-dir-"+DriveMarkdown.identity(row.getString("id")),DriveMarkdown.version(row));
                        pending.add(new String[]{NoteFolder.id(row.getString("id")),NoteProtocol.folder(current[1].isEmpty()?name:current[1]+"/"+name),String.valueOf(depth+1),pathClock.toString()});
                    }else if(DriveMarkdown.markdown(name)&&!mime.startsWith("application/vnd.google-apps.")){
                        if(row.optLong("size")>DriveMarkdown.MAX_FILE_BYTES)throw new IllegalArgumentException("Markdown 文件超过2 MiB："+name);
                        String id=NoteFolder.id(row.getString("id"));Response content=transport.request("GET","https://www.googleapis.com/drive/v3/files/"+id+"?alt=media&supportsAllDrives=true",token,"text/markdown",null);check(content);
                        JSONArray parts=DriveMarkdown.notes(row,current[1],content.body,previous.getJSONArray("notes"));JSONObject pathClock=new JSONObject(current[3]);
                        for(int part=0;part<parts.length();part++){JSONObject note=parts.getJSONObject(part);if(!note.getBoolean("deleted")&&++visibleNotes>NoteProtocol.MAX_NOTES)throw new IllegalArgumentException("Markdown 导入及长文分篇超过500篇，请选择较小的目录");java.util.Iterator<String> keys=pathClock.keys();while(keys.hasNext()){String key=keys.next();note.getJSONObject("clock").put(key,pathClock.getLong(key));}notes.put(note);}
                        if(notes.length()>NoteProtocol.MAX_RECORDS)throw new IllegalArgumentException("Markdown 分篇及删除记录超过1500条，请选择较小的目录");
                    }
                }
                page=listing.optString("nextPageToken");
            }while(!page.isEmpty());
        }
        return NoteProtocol.document(notes);
    }
    private JSONArray listKind(String token,String kind)throws Exception{
        String query="trashed = false and appProperties has { key='kind' and value='"+kind+"' }";
        String url="https://www.googleapis.com/drive/v3/files?spaces=appDataFolder&q="+encoded(query)+"&orderBy="+encoded("createdTime desc")+"&pageSize=20&fields="+encoded("files(id,name,createdTime,size),nextPageToken");
        Response response=transport.request("GET",url,token,null,null);check(response);
        JSONArray files=new JSONObject(new String(response.body,StandardCharsets.UTF_8)).getJSONArray("files"),safe=new JSONArray();
        for(int i=0;i<files.length()&&i<20;i++){JSONObject row=files.getJSONObject(i);if(!row.optString("id").matches("[a-zA-Z0-9_-]{1,200}"))continue;safe.put(JsonData.object("id",row.getString("id"),"name",row.optString("name"),"createdTime",row.optString("createdTime"),"size",row.optString("size")));}return safe;
    }
    JSONObject download(String token,String file)throws Exception{
        if(!file.matches("[a-zA-Z0-9_-]{1,200}"))throw new IllegalArgumentException("云端文件ID无效");
        Response response=transport.request("GET","https://www.googleapis.com/drive/v3/files/"+file+"?alt=media",token,null,null);check(response);return CloudProtocol.parse(response.body);
    }
    JSONObject downloadStory(String token,String file)throws Exception{if(!file.matches("[a-zA-Z0-9_-]{1,200}"))throw new IllegalArgumentException("云端故事文件ID无效");Response response=transport.request("GET","https://www.googleapis.com/drive/v3/files/"+file+"?alt=media",token,null,null);check(response);JSONObject doc=new JSONObject(new String(response.body,StandardCharsets.UTF_8));if(!STORY_FORMAT.equals(doc.optString("format")))throw new IllegalArgumentException("云端角色故事格式无效");return doc;}
    JSONObject uploadStory(String token,JSONObject document)throws Exception{return uploadDocument(token,document,STORY_FORMAT,"android-story-");}
    JSONObject downloadNotes(String token,String file)throws Exception{
        if(!file.matches("[a-zA-Z0-9_-]{1,200}"))throw new IllegalArgumentException("云端笔记文件ID无效");
        Response response=transport.request("GET","https://www.googleapis.com/drive/v3/files/"+file+"?alt=media",token,null,null);check(response);return NoteProtocol.parse(response.body);
    }
    JSONObject upload(String token,JSONObject document)throws Exception{return uploadDocument(token,CloudProtocol.validate(document),CloudProtocol.FORMAT,"android-pet-");}
    JSONObject uploadNotes(String token,JSONObject document)throws Exception{return uploadDocument(token,NoteProtocol.validate(document),NoteProtocol.FORMAT,"android-notes-");}
    JSONObject uploadNotes(String token,JSONObject document,String folder)throws Exception{
        if(folder==null||folder.isEmpty())return uploadNotes(token,document);
        return uploadDocument(token,NoteProtocol.validate(document),NoteProtocol.FORMAT,"android-notes-",NoteFolder.id(folder));
    }
    private JSONObject uploadDocument(String token,JSONObject clean,String kind,String prefix)throws Exception{return uploadDocument(token,clean,kind,prefix,"appDataFolder");}
    private JSONObject uploadDocument(String token,JSONObject clean,String kind,String prefix,String parent)throws Exception{
        CloudPrivacy.check(clean.toString());byte[] json=clean.toString().getBytes(StandardCharsets.UTF_8);
        if(json.length>CloudProtocol.MAX_BYTES)throw new IllegalArgumentException("备份超过32 MiB，未上传");
        String name=prefix+java.time.format.DateTimeFormatter.ofPattern("uuuuMMdd-HHmmss").withZone(java.time.ZoneOffset.UTC).format(java.time.Instant.now())+"-"+CloudProtocol.id()+".json";
        JSONObject metadata=JsonData.object("name",name,"parents",new JSONArray().put(parent),"appProperties",JsonData.object("kind",kind));
        if(json.length>5*1024*1024){
            Response session=transport.request("POST","https://www.googleapis.com/upload/drive/v3/files?uploadType=resumable&supportsAllDrives=true&fields=id,name,createdTime",token,"application/json; charset=UTF-8",metadata.toString().getBytes(StandardCharsets.UTF_8));check(session);
            if(session.location==null)throw new IOException("Google未返回上传会话地址");
            URI location=URI.create(session.location);
            if(!"https".equalsIgnoreCase(location.getScheme())||!("www.googleapis.com".equals(location.getHost())||"content.googleapis.com".equals(location.getHost()))||location.getUserInfo()!=null||!location.getPath().startsWith("/upload/drive/v3/files"))
                throw new IllegalArgumentException("Google上传会话地址不符，未发送备份内容");
            Response uploaded=transport.request("PUT",session.location,token,"application/json; charset=UTF-8",json);check(uploaded);
            JSONObject result=new JSONObject(new String(uploaded.body,StandardCharsets.UTF_8));return JsonData.object("id",result.getString("id"),"name",result.optString("name"),"createdTime",result.optString("createdTime"));
        }
        String boundary="pet-"+UUID.randomUUID();ByteArrayOutputStream payload=new ByteArrayOutputStream();
        payload.write(("--"+boundary+"\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n"+metadata+"\r\n--"+boundary+"\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        payload.write(json);payload.write(("\r\n--"+boundary+"--\r\n").getBytes(StandardCharsets.UTF_8));
        Response response=transport.request("POST","https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&supportsAllDrives=true&fields=id,name,createdTime",token,"multipart/related; boundary="+boundary,payload.toByteArray());check(response);
        JSONObject result=new JSONObject(new String(response.body,StandardCharsets.UTF_8));return JsonData.object("id",result.getString("id"),"name",result.optString("name"),"createdTime",result.optString("createdTime"));
    }
    static void check(Response response)throws Failure{
        if(response.status>=200&&response.status<300)return;
        java.util.Set<String> reasons=new java.util.HashSet<>();
        try{JSONObject error=new JSONObject(new String(response.body,StandardCharsets.UTF_8)).getJSONObject("error");JSONArray errors=error.optJSONArray("errors");if(errors!=null)for(int i=0;i<errors.length();i++)reasons.add(errors.getJSONObject(i).optString("reason"));JSONArray details=error.optJSONArray("details");if(details!=null)for(int i=0;i<details.length();i++)reasons.add(details.getJSONObject(i).optString("reason"));}catch(Exception ignored){}
        if(response.status==401)throw new Failure("Google Drive 授权已过期，请重新授权后重试",true);
        if(reasons.contains("accessNotConfigured")||reasons.contains("SERVICE_DISABLED"))throw new Failure("当前 Google Cloud 项目的 Drive API 未启用，请在同一项目中启用",false);
        if(response.status==429||reasons.contains("rateLimitExceeded")||reasons.contains("userRateLimitExceeded")||reasons.contains("quotaExceeded")||reasons.contains("dailyLimitExceeded")||reasons.contains("storageQuotaExceeded"))throw new Failure("Google Drive 配额或频率限制，请稍后重试或检查项目配额",false);
        if(reasons.contains("insufficientPermissions")||reasons.contains("ACCESS_TOKEN_SCOPE_INSUFFICIENT"))throw new Failure("Google Drive授权范围不足，请重新授权当前操作；文件夹需重新选择并授予访问权限",true);
        if(response.status==403)throw new Failure("Google Drive 拒绝访问（403），请检查当前文件或文件夹授权、OAuth项目配置或组织策略",false);
        if(response.status==404)throw new Failure("云端文件或文件夹不存在、已删除或当前账号无权读取，请重新选择或刷新列表",false);
        if(response.status>=500)throw new Failure("Google Drive 服务暂时不可用，请稍后重试",false);
        throw new Failure("Google Drive 请求失败（HTTP "+response.status+"）",false);
    }
    private Response network(String method,String url,String token,String type,byte[] body)throws IOException{
        if(cancelled)throw new IOException("操作已取消");
        HttpURLConnection current=(HttpURLConnection)new URL(url).openConnection();connection=current;
        try{
            current.setConnectTimeout(15000);current.setReadTimeout(30000);current.setInstanceFollowRedirects(false);current.setRequestMethod(method);current.setRequestProperty("Authorization","Bearer "+token);
            if(body!=null){if(url.contains("uploadType=resumable")&&method.equals("POST"))current.setRequestProperty("X-Upload-Content-Type","application/json");if(method.equals("PUT"))current.setRequestProperty("Content-Range","bytes 0-"+(body.length-1)+"/"+body.length);current.setDoOutput(true);current.setRequestProperty("Content-Type",type);current.setFixedLengthStreamingMode(body.length);try(OutputStream stream=current.getOutputStream()){for(int i=0;i<body.length;i+=8192){if(cancelled)throw new IOException("操作已取消");stream.write(body,i,Math.min(8192,body.length-i));}}}
            int status=current.getResponseCode(),limit=status>=200&&status<300?("text/markdown".equals(type)?DriveMarkdown.MAX_FILE_BYTES:CloudProtocol.MAX_BYTES):1024*1024;InputStream stream=status<400?current.getInputStream():current.getErrorStream();
            ByteArrayOutputStream out=new ByteArrayOutputStream();if(stream!=null)try(InputStream input=stream){byte[] buffer=new byte[8192];int read;while((read=input.read(buffer))!=-1){if(cancelled)throw new IOException("操作已取消");if(out.size()+read>limit)throw new IOException("云端响应超过允许大小，未恢复数据");out.write(buffer,0,read);}}
            return new Response(status,out.toByteArray(),current.getHeaderField("Location"));
        }finally{current.disconnect();if(connection==current)connection=null;}
    }
}
