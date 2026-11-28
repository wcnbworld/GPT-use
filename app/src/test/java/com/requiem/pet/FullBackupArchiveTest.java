package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.json.*;
public class FullBackupArchiveTest {
    private final char[] password="测试密码123".toCharArray();
    private JSONObject info(){return JsonData.object("format",1,"createdAt",1780000000000L,"versionCode",239,"package","com.requiem.pet");}
    private File dir()throws Exception{return Files.createTempDirectory("backup-test-").toFile();}
    private void put(File root,String name,byte[] bytes)throws Exception{File target=new File(root,name);target.getParentFile().mkdirs();Files.write(target.toPath(),bytes);}
    private byte[] archive()throws Exception{File source=dir();try{put(source,"preferences.json","{\"ai-settings\":{}}".getBytes("UTF-8"));byte[] data=new byte[FullBackupArchive.BLOCK*3+127];new Random(42).nextBytes(data);put(source,"files/frames/cat/frame.png",data);put(source,"no_backup/voice/model.onnx",new byte[]{1,2,3});ByteArrayOutputStream out=new ByteArrayOutputStream();FullBackupArchive.pack(source,out,password,info(),n->{});return out.toByteArray();}finally{BackupSwap.remove(source);}}
    @Test public void encryptedRoundTripPreservesLargeAssetsAndDate()throws Exception{
        byte[] encoded=archive();File restored=dir();try{JSONObject meta=FullBackupArchive.unpack(new ByteArrayInputStream(encoded),restored,password,n->{});assertEquals(info().optLong("createdAt"),meta.optLong("createdAt"));assertEquals(3,meta.getJSONArray("entries").length());byte[] expected=new byte[FullBackupArchive.BLOCK*3+127];new Random(42).nextBytes(expected);assertArrayEquals(expected,Files.readAllBytes(new File(restored,"files/frames/cat/frame.png").toPath()));assertFalse(new String(encoded,"ISO-8859-1").contains("ai-settings"));}finally{BackupSwap.remove(restored);}}
    private void rejected(byte[] bytes,char[] key)throws Exception{File target=dir();try{try{FullBackupArchive.unpack(new ByteArrayInputStream(bytes),target,key,n->{});fail("accepted damaged backup");}catch(IOException expected){}}finally{BackupSwap.remove(target);}}
    @Test public void wrongPasswordAndModifiedHeaderAreRejected()throws Exception{byte[] bytes=archive();rejected(bytes,"wrong-password".toCharArray());byte[] changed=bytes.clone();String raw=new String(changed,"ISO-8859-1");int at=raw.indexOf("1780000000000");assertTrue(at>0);changed[at]='2';rejected(changed,password);}
    @Test public void alteredBlocksTruncationAndTrailingBytesAreRejected()throws Exception{byte[] bytes=archive();byte[] changed=bytes.clone();changed[changed.length/2]^=1;rejected(changed,password);rejected(Arrays.copyOf(bytes,bytes.length-1),password);rejected(Arrays.copyOf(bytes,bytes.length-20),password);byte[] more=Arrays.copyOf(bytes,bytes.length+1);rejected(more,password);}
    @Test public void unsafeAndUnknownArchivePathsAreRejected()throws Exception{File root=dir();try{for(String name:new String[]{"../escape","files/../../escape","/files/foo","files\\foo","unknown/file","files/./foo","files//foo"}){try{FullBackupArchive.safe(root,name);fail(name);}catch(IOException expected){}}}finally{BackupSwap.remove(root);}}
    @Test public void encryptedZipWithMissingOrChangedManifestIsRejected()throws Exception{
        for(String manifest:new String[]{"{}",JsonData.object("createdAt",1780000000000L,"versionCode",239,"entries",new JSONArray()).toString()}){
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();try(ZipOutputStream zip=new ZipOutputStream(new FullBackupArchive.BlocksOut(bytes,password,info()))){zip.putNextEntry(new ZipEntry("preferences.json"));zip.write("{}".getBytes("UTF-8"));zip.closeEntry();zip.putNextEntry(new ZipEntry("manifest.json"));zip.write(manifest.getBytes("UTF-8"));zip.closeEntry();}
            File target=dir();try{try{FullBackupArchive.unpack(new ByteArrayInputStream(bytes.toByteArray()),target,password,n->{});fail();}catch(Exception expected){}}finally{BackupSwap.remove(target);}
        }
    }
}
