package com.requiem.pet;
import android.content.Context;
import android.util.Base64;
import java.io.*;
import org.json.*;
/** Notes synchronize as text. Explicitly saved screenshots stay in this installation only. */
final class QuickClips {
    private static File folder(Context c){return new File(c.getNoBackupFilesDir(),"quick-clips");}
    static File image(Context c,String id){if(id==null||!id.matches("[a-fA-F0-9-]{36}"))return null;File f=new File(folder(c),id+".jpg");return f.isFile()?f:null;}
    static java.util.Set<String> imageIds(Context c){java.util.Set<String> out=new java.util.HashSet<>();File[] files=folder(c).listFiles();if(files!=null)for(File f:files)if(f.getName().matches("[a-fA-F0-9-]{36}\\.jpg"))out.add(f.getName().substring(0,36));return out;}
    static String save(Context c,String summary,String image,String app)throws Exception{
        String body=LifeMemory.cut(summary==null?"":summary.trim(),3000);if(body.isEmpty()||body.equals("[SILENT]"))throw new IllegalArgumentException("没有识别到可保存的内容，请重新打开页面后再试");
        AiController.get(c).validateSharedSource(body);
        File temp=null;boolean screenshot=false;
        if(image!=null){byte[] data=Base64.decode(image,Base64.DEFAULT);if(data.length>6*1024*1024||data.length<3||(data[0]&255)!=255||(data[1]&255)!=216)throw new IllegalArgumentException("原图无效，未保存笔记");File dir=folder(c);if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("无法创建本机截图目录");long bytes=0;File[] files=dir.listFiles();if(files!=null)for(File f:files)bytes+=f.length();if(bytes+data.length>200L*1024*1024)throw new IllegalArgumentException("本机收藏截图已达200MB，请删除不需要的收藏再试");temp=File.createTempFile("clip-",".jpg",dir);try(FileOutputStream out=new FileOutputStream(temp)){out.write(data);}catch(IOException failure){temp.delete();throw failure;}screenshot=true;}
        try{
            String text=body+"\n\n来源："+LifeMemory.cut(app,100)+"\n记录时间："+java.time.ZonedDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))+(screenshot?"\n原始截图仅保存在本机，可在此笔记中查看；云端只同步文字。":"");
            // Stage the note ID and image before committing either user-visible record.
            return ReminderStore.saveClip(c,text,temp);
        }finally{if(temp!=null)temp.delete();}
    }
    static String recall(Context c){JSONArray rows=ReminderStore.snapshot(c).optJSONArray("items");java.util.List<JSONObject> notes=new java.util.ArrayList<>();if(rows!=null)for(int i=0;i<rows.length();i++){JSONObject row=rows.optJSONObject(i);JSONArray tags=row==null?null:row.optJSONArray("tags");if(row==null||!"note".equals(row.optString("kind"))||tags==null)continue;for(int j=0;j<tags.length();j++)if("随手记".equals(tags.optString(j))){notes.add(row);break;}}
        notes.sort((a,b)->Long.compare(b.optLong("created"),a.optLong("created")));StringBuilder out=new StringBuilder();for(int i=0;i<Math.min(5,notes.size());i++){if(i>0)out.append("\n\n");out.append(LifeMemory.cut(notes.get(i).optString("text"),650));}
        return out.length()==0?"还没有这类随手记。打开想保存的页面，说“帮我记一下这个”即可。":"最近保存的内容：\n"+out;
    }
    static void remove(Context c,String id){File file=image(c,id);if(file!=null)file.delete();}
}
