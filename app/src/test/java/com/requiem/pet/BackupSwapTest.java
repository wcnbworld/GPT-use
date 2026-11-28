package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.json.*;
public class BackupSwapTest {
    static class Death extends Error{}
    private File setup()throws Exception{File data=Files.createTempDirectory("backup-swap-").toFile(),work=new File(data,"work"),stage=new File(work,"restore-test");for(String root:BackupSwap.ROOTS){put(new File(data,root),"old");put(new File(stage,root),"new");}BackupSwap.write(new File(work,"restore.json"),JsonData.object("stage","restore-test","state","pending","createdAt",123));return data;}
    private void put(File dir,String text)throws Exception{dir.mkdirs();Files.write(new File(dir,"data").toPath(),text.getBytes("UTF-8"));}
    private void verify(File data,String expected)throws Exception{for(String root:BackupSwap.ROOTS)assertEquals(expected,new String(Files.readAllBytes(new File(data,root+"/data").toPath()),"UTF-8"));}
    @Test public void recoveryFinishesAfterEveryRenameAndBeforeOrAfterCommit()throws Exception{
        List<String> phases=new ArrayList<>();for(String root:BackupSwap.ROOTS)for(String prefix:new String[]{"before-old:","after-old:","after-new:"})phases.add(prefix+root);phases.add("before-commit");phases.add("committed");
        for(String phase:phases){File data=setup(),work=new File(data,"work");try{try{BackupSwap.run(data,work,at->{if(at.equals(phase))throw new Death();},tx->{});fail();}catch(Death expected){}BackupSwap.run(data,work,at->{},tx->assertEquals(123,tx.optLong("createdAt")));verify(data,"new");assertFalse(new File(work,"restore.json").exists());}finally{BackupSwap.remove(data);}}
    }
    @Test public void fileFailureRollsBackAllRoots()throws Exception{File data=setup(),work=new File(data,"work");try{try{BackupSwap.run(data,work,at->{if(at.equals("after-new:databases"))throw new IOException("disk failure");},tx->fail());fail();}catch(IOException expected){}verify(data,"old");assertFalse(new File(work,"restore.json").exists());}finally{BackupSwap.remove(data);}}
    @Test public void interruptedRollbackResumesWithoutOverwritingRestoredRoots()throws Exception{File data=setup(),work=new File(data,"work");try{try{BackupSwap.run(data,work,at->{if(at.equals("after-new:databases"))throw new IOException("failure");if(at.equals("rollback:files"))throw new Death();},tx->fail());fail();}catch(Death expected){}BackupSwap.run(data,work,at->{},tx->fail());verify(data,"old");assertFalse(new File(work,"restore.json").exists());}finally{BackupSwap.remove(data);}}
}
