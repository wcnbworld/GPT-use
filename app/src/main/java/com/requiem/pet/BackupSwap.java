package com.requiem.pet;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import org.json.*;

/** Restart-only directory transaction. Each rename can be replayed after process death. */
final class BackupSwap {
    interface Checkpoint {void at(String phase)throws Exception;}
    interface Committed {void accept(JSONObject transaction)throws Exception;}
    static final String[] ROOTS={"files","databases","shared_prefs","no_backup"};
    static JSONObject read(File file)throws Exception{return new JSONObject(new String(Files.readAllBytes(file.toPath()),StandardCharsets.UTF_8));}
    static void write(File file,JSONObject value)throws Exception{
        File pending=new File(file+".new");try(FileOutputStream out=new FileOutputStream(pending)){out.write(value.toString().getBytes(StandardCharsets.UTF_8));out.getFD().sync();}
        Files.move(pending.toPath(),file.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
    }
    static void remove(File file)throws IOException{if(!file.exists())return;if(Files.isSymbolicLink(file.toPath()))throw new IOException("恢复目录含符号链接");if(file.isDirectory()){File[] list=file.listFiles();if(list==null)throw new IOException("恢复目录无法读取");for(File child:list)remove(child);}if(!file.delete())throw new IOException("恢复临时目录无法清理");}
    static void rename(File from,File to)throws IOException{if(!from.renameTo(to))throw new IOException("恢复目录切换失败");}
    static void run(File data,File work,Checkpoint check,Committed committed)throws Exception{
        File journal=new File(work,"restore.json");if(!journal.exists())return;JSONObject tx=read(journal);String name=tx.getString("stage");if(!name.matches("restore-[a-zA-Z0-9-]+"))throw new IOException("恢复记录无效");File stage=new File(work,name),old=new File(work,"rollback");if(!old.isDirectory()&&!old.mkdirs())throw new IOException("无法准备回滚目录");
        if(tx.optString("state").equals("rollback")){rollback(data,old,check);remove(stage);remove(old);remove(journal);return;}
        if(!tx.optString("state").equals("committed")){
            try{
                for(String root:ROOTS){File live=new File(data,root),before=new File(old,root),incoming=new File(stage,root);
                    if(before.exists()){
                        if(!incoming.exists()&&live.exists())continue;
                        if(live.exists())throw new IOException("恢复目录状态不一致");
                    }else{
                        if(!incoming.isDirectory())throw new IOException("恢复内容缺失");
                        check.at("before-old:"+root);
                        if(live.exists())rename(live,before);else if(!before.mkdir())throw new IOException("无法记录原目录");
                        check.at("after-old:"+root);
                    }
                    if(!incoming.isDirectory())throw new IOException("恢复内容缺失");rename(incoming,live);check.at("after-new:"+root);
                }
                check.at("before-commit");tx.put("state","committed").put("importedAt",System.currentTimeMillis());write(journal,tx);
            }catch(Exception failure){tx.put("state","rollback");write(journal,tx);rollback(data,old,check);remove(stage);remove(old);remove(journal);throw failure;}
        }
        check.at("committed");committed.accept(tx);remove(old);remove(stage);remove(journal);
    }
    private static void rollback(File data,File old,Checkpoint check)throws Exception{
        for(String root:ROOTS){File before=new File(old,root),live=new File(data,root);if(before.exists()){remove(live);rename(before,live);check.at("rollback:"+root);}}
    }
}
