package com.requiem.pet;
import org.junit.Test;
import org.json.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import static org.junit.Assert.*;
public class NoteFolderTest {
 private JSONObject folder(String mime,boolean writable,boolean trash){return JsonData.object("id","chosen-folder","name","生活笔记","mimeType",mime,"trashed",trash,"capabilities",JsonData.object("canAddChildren",writable));}
 @Test public void onlyOneWritableFolderCanBeConnected()throws Exception{assertEquals("chosen-folder",NoteFolder.picked(" chosen-folder "));assertEquals("生活笔记",NoteFolder.metadata(folder(NoteFolder.MIME,true,false)).getString("name"));for(JSONObject value:Arrays.asList(folder("text/plain",true,false),folder(NoteFolder.MIME,false,false),folder(NoteFolder.MIME,true,true)))try{NoteFolder.metadata(value);fail();}catch(IllegalArgumentException expected){}}
 @Test public void cancelledMultipleAndInjectedPickerValuesAreRejected(){for(String id:new String[]{null,"","a,b","a' in parents","../folder","https://drive.google.com/folder/abc"})try{NoteFolder.picked(id);fail();}catch(IllegalArgumentException expected){}}
 @Test public void selectedFolderQueryAndUploadNeverTargetOtherFolders()throws Exception{
  List<String> calls=new ArrayList<>();NoteProtocolTest fixture=new NoteProtocolTest();JSONObject doc=fixture.doc(fixture.row("a","笔记正文","device-a",10));
  DriveApi api=new DriveApi((method,url,token,type,body)->{String decoded=java.net.URLDecoder.decode(url,"UTF-8");calls.add(decoded);
   if(method.equals("POST")){String uploaded=new String(body,StandardCharsets.UTF_8);assertTrue(uploaded.contains("\"parents\":[\"chosen-folder\"]"));assertFalse(uploaded.contains("appDataFolder"));assertTrue(uploaded.contains("requiem-notes-v1"));return new DriveApi.Response(200,"{\"id\":\"new-snapshot\"}".getBytes(StandardCharsets.UTF_8));}
   if(decoded.contains("capabilities"))return new DriveApi.Response(200,folder(NoteFolder.MIME,true,false).toString().getBytes(StandardCharsets.UTF_8));
   assertTrue(decoded.contains("spaces=drive"));assertTrue(decoded.contains("'chosen-folder' in parents"));assertTrue(decoded.contains("requiem-notes-v1"));assertTrue(decoded.contains("pageSize=20"));assertFalse(decoded.contains("requiem-backup-v1"));return new DriveApi.Response(200,"{\"files\":[]}".getBytes(StandardCharsets.UTF_8));});
  api.noteFolder("fake-token","chosen-folder");assertEquals(0,api.listNotes("fake-token","chosen-folder").length());api.uploadNotes("fake-token",doc,"chosen-folder");assertEquals(3,calls.size());
 }
 @Test public void invalidFolderCannotStartANetworkOperation()throws Exception{DriveApi api=new DriveApi((a,b,c,d,e)->{fail();return null;});try{api.listNotes("fake-token","bad'folder");fail();}catch(IllegalArgumentException expected){}}
}
