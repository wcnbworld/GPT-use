package com.requiem.pet;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.zip.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import org.json.*;

/** Portable, bounded-memory encrypted archive. No Android dependencies. */
final class FullBackupArchive {
    static final int BLOCK=262144, ITERATIONS=150000;
    static final long MAX_BYTES=32L*1024*1024*1024;
    private static final byte[] MAGIC="REQUIEM-BACKUP-1\n".getBytes(StandardCharsets.UTF_8);
    interface Progress {void update(long bytes);}
    static void password(char[] password){if(password.length<6||password.length>256)throw new IllegalArgumentException("备份密码需要6至256个字符");}
    private static byte[] random(int count){byte[] b=new byte[count];new SecureRandom().nextBytes(b);return b;}
    private static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte v:b)s.append(String.format(Locale.ROOT,"%02x",v&255));return s.toString();}
    private static SecretKey key(char[] p,byte[] salt)throws Exception{
        password(p);PBEKeySpec spec=new PBEKeySpec(p,salt,ITERATIONS,256);
        try{return new SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded(),"AES");}finally{spec.clearPassword();}
    }
    private static byte[] crypt(int mode,SecretKey key,byte[] prefix,int index,int length,byte[] header,byte[] data)throws IOException{
        try{byte[] iv=java.nio.ByteBuffer.allocate(12).put(prefix).putInt(index).array();Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode,key,new GCMParameterSpec(128,iv));cipher.updateAAD(header);cipher.updateAAD(java.nio.ByteBuffer.allocate(8).putInt(index).putInt(length).array());return cipher.doFinal(data);
        }catch(Exception failure){throw new IOException("备份密码错误或文件已损坏",failure);}
    }
    static final class BlocksOut extends OutputStream {
        final DataOutputStream out;final SecretKey key;final byte[] prefix,header;final ByteArrayOutputStream buffer=new ByteArrayOutputStream(BLOCK);int index;boolean closed;
        BlocksOut(OutputStream output,char[] password,JSONObject info)throws Exception{
            out=new DataOutputStream(output);byte[] salt=random(16);prefix=random(8);key=key(password,salt);
            JSONObject value=new JSONObject(info.toString());value.put("format",1).put("salt",Base64.getEncoder().encodeToString(salt)).put("nonce",Base64.getEncoder().encodeToString(prefix));
            header=value.toString().getBytes(StandardCharsets.UTF_8);out.write(MAGIC);out.writeInt(header.length);out.write(header);
        }
        void block(byte[] bytes)throws IOException{if(index==Integer.MAX_VALUE)throw new IOException("备份文件过大");out.writeInt(bytes.length);out.write(crypt(Cipher.ENCRYPT_MODE,key,prefix,index++,bytes.length,header,bytes));}
        @Override public void write(int b)throws IOException{buffer.write(b);if(buffer.size()==BLOCK)flush();}
        @Override public void write(byte[] b,int off,int length)throws IOException{while(length>0){int n=Math.min(BLOCK-buffer.size(),length);buffer.write(b,off,n);off+=n;length-=n;if(buffer.size()==BLOCK)flush();}}
        @Override public void flush()throws IOException{if(buffer.size()>0){block(buffer.toByteArray());buffer.reset();}out.flush();}
        @Override public void close()throws IOException{if(closed)return;closed=true;try{flush();block(new byte[0]);}finally{out.close();}}
    }
    static final class BlocksIn extends InputStream {
        final DataInputStream in;final SecretKey key;final byte[] prefix,header;final JSONObject info;int index;byte[] block=new byte[0];int offset;boolean ended;
        BlocksIn(InputStream input,char[] password)throws Exception{
            in=new DataInputStream(input);byte[] magic=new byte[MAGIC.length];in.readFully(magic);if(!Arrays.equals(magic,MAGIC))throw new IOException("请选择桌宠完整备份文件（.rqbackup）");
            int length=in.readInt();if(length<2||length>16384)throw new IOException("备份头无效");header=new byte[length];in.readFully(header);info=new JSONObject(new String(header,StandardCharsets.UTF_8));
            if(info.optInt("format")!=1)throw new IOException("此备份格式暂不支持");byte[] salt=Base64.getDecoder().decode(info.getString("salt"));prefix=Base64.getDecoder().decode(info.getString("nonce"));if(salt.length!=16||prefix.length!=8)throw new IOException("备份头无效");key=key(password,salt);
        }
        boolean next()throws IOException{
            if(ended)return false;int length;try{length=in.readInt();}catch(EOFException missing){throw new IOException("备份文件未完整写入",missing);}
            if(length<0||length>BLOCK||index==Integer.MAX_VALUE)throw new IOException("备份数据块无效");byte[] encrypted=new byte[length+16];in.readFully(encrypted);block=crypt(Cipher.DECRYPT_MODE,key,prefix,index++,length,header,encrypted);offset=0;
            if(length==0){ended=true;if(in.read()!=-1)throw new IOException("备份包含多余数据");return false;}return true;
        }
        @Override public int read()throws IOException{if(offset==block.length&&!next())return -1;return block[offset++]&255;}
        @Override public int read(byte[] b,int off,int len)throws IOException{if(len==0)return 0;if(offset==block.length&&!next())return -1;int n=Math.min(len,block.length-offset);System.arraycopy(block,offset,b,off,n);offset+=n;return n;}
        @Override public void close()throws IOException{in.close();}
    }
    static File safe(File root,String name)throws IOException{
        if(name.isEmpty()||name.contains("\\")||name.startsWith("/")||Arrays.asList(name.split("/",-1)).contains("..")||Arrays.asList(name.split("/",-1)).contains(".")||Arrays.asList(name.split("/",-1)).contains(""))throw new IOException("备份路径无效");
        if(!name.equals("preferences.json")&&!name.equals("manifest.json")&&!name.startsWith("files/")&&!name.startsWith("databases/")&&!name.startsWith("no_backup/"))throw new IOException("备份包含未知目录");
        File file=new File(root,name);if(!file.getCanonicalPath().startsWith(root.getCanonicalPath()+File.separator))throw new IOException("备份路径越界");return file;
    }
    static JSONObject pack(File source,OutputStream output,char[] password,JSONObject info,Progress progress)throws Exception{
        JSONArray entries=new JSONArray();long[] total={0};
        try(ZipOutputStream zip=new ZipOutputStream(new BlocksOut(output,password,info))){
            zip.setLevel(Deflater.BEST_SPEED);
            for(String name:new String[]{"preferences.json","files","databases","no_backup"})add(source,new File(source,name),zip,entries,total,progress);
            JSONObject manifest=new JSONObject(info.toString()).put("entries",entries).put("bytes",total[0]);
            zip.putNextEntry(new ZipEntry("manifest.json"));zip.write(manifest.toString().getBytes(StandardCharsets.UTF_8));zip.closeEntry();return manifest;
        }
    }
    private static void add(File root,File file,ZipOutputStream zip,JSONArray entries,long[] total,Progress progress)throws Exception{
        if(!file.exists())return;if(java.nio.file.Files.isSymbolicLink(file.toPath()))throw new IOException("不支持备份符号链接");
        if(file.isDirectory()){File[] children=file.listFiles();if(children==null)throw new IOException("无法读取备份目录");Arrays.sort(children,Comparator.comparing(File::getName));for(File child:children)add(root,child,zip,entries,total,progress);return;}
        if(entries.length()>=100000)throw new IOException("备份文件数量过多");String name=root.toPath().relativize(file.toPath()).toString().replace(File.separatorChar,'/');safe(root,name);
        MessageDigest hash=MessageDigest.getInstance("SHA-256");long size=0,modified=file.lastModified(),expected=file.length();zip.putNextEntry(new ZipEntry(name));
        try(InputStream in=new FileInputStream(file)){byte[] bytes=new byte[65536];int n;while((n=in.read(bytes))!=-1){size+=n;total[0]+=n;if(total[0]>MAX_BYTES)throw new IOException("备份超过32GB限制");zip.write(bytes,0,n);hash.update(bytes,0,n);progress.update(total[0]);}}
        if(size!=expected||modified!=file.lastModified())throw new IOException("备份期间数据发生变化，请稍后重试");zip.closeEntry();entries.put(new JSONObject().put("path",name).put("size",size).put("sha256",hex(hash.digest())));
    }
    static JSONObject unpack(InputStream input,File target,char[] password,Progress progress)throws Exception{
        Map<String,JSONObject> actual=new HashMap<>();long total=0;byte[] bytes=new byte[65536];JSONObject manifest;
        try(BlocksIn decrypted=new BlocksIn(input,password);ZipInputStream zip=new ZipInputStream(decrypted)){
            for(ZipEntry entry;(entry=zip.getNextEntry())!=null;){String name=entry.getName();if(entry.isDirectory())throw new IOException("备份目录条目无效");File file=safe(target,name);if(actual.containsKey(name)||actual.size()>=100001)throw new IOException("备份条目重复或过多");
                File parent=file.getParentFile();if(!parent.isDirectory()&&!parent.mkdirs())throw new IOException("空间不足或目录不可写");MessageDigest hash=MessageDigest.getInstance("SHA-256");long size=0;
                try(OutputStream out=new FileOutputStream(file)){int n;while((n=zip.read(bytes))!=-1){size+=n;total+=n;if(target.getUsableSpace()<32L*1024*1024+n)throw new IOException("可用空间不足，原数据保留");if(total>MAX_BYTES||(name.equals("manifest.json")&&size>32*1024*1024)||(name.equals("preferences.json")&&size>128*1024*1024))throw new IOException("备份内容超过限制");out.write(bytes,0,n);hash.update(bytes,0,n);progress.update(total);}}
                actual.put(name,new JSONObject().put("size",size).put("sha256",hex(hash.digest())));zip.closeEntry();
            }
            while(decrypted.read(bytes)!=-1){} // Authenticate the final record, including truncated ZIP tails.
            File meta=new File(target,"manifest.json");if(!meta.isFile())throw new IOException("备份清单缺失");manifest=new JSONObject(new String(java.nio.file.Files.readAllBytes(meta.toPath()),StandardCharsets.UTF_8));
            if(manifest.optLong("createdAt")!=decrypted.info.optLong("createdAt")||manifest.optLong("versionCode")!=decrypted.info.optLong("versionCode"))throw new IOException("备份日期或版本校验失败");
        }
        JSONArray entries=manifest.getJSONArray("entries");if(entries.length()!=actual.size()-1)throw new IOException("备份清单数量不符");Set<String> seen=new HashSet<>();
        for(int i=0;i<entries.length();i++){JSONObject expected=entries.getJSONObject(i);String path=expected.getString("path");JSONObject got=actual.get(path);if(!seen.add(path)||got==null||(got.optLong("size",-1)!=expected.getLong("size")||!got.optString("sha256").equals(expected.getString("sha256"))))throw new IOException("备份完整性校验失败");}
        if(!actual.containsKey("preferences.json"))throw new IOException("设置文件缺失");return manifest;
    }
}
