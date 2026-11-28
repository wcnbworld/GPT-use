package com.requiem.pet;
import org.junit.Test;
import org.json.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.junit.Assert.*;
public class NoteDriveTest {
    @Test public void notesUseSeparateAppDataKindAndWhitelistAndFreshFiles()throws Exception{
        NoteProtocolTest fixture=new NoteProtocolTest();JSONObject document=fixture.doc(fixture.row("a","正文","device-a",10));document.put("api_key","must-not-upload");List<String> uploads=new ArrayList<>();
        DriveApi api=new DriveApi((method,url,token,type,body)->{assertEquals("placeholder",token);if(method.equals("POST")){uploads.add(new String(body,StandardCharsets.UTF_8));return new DriveApi.Response(200,"{\"id\":\"new-file\"}".getBytes(StandardCharsets.UTF_8));}if(url.contains("alt=media"))return new DriveApi.Response(200,document.toString().getBytes(StandardCharsets.UTF_8));String decoded=java.net.URLDecoder.decode(url,"UTF-8");assertTrue(decoded.contains("spaces=appDataFolder"));assertTrue(decoded.contains("requiem-notes-v1"));assertFalse(decoded.contains("requiem-backup-v1"));assertTrue(decoded.contains("pageSize=20"));return new DriveApi.Response(200,"{\"files\":[{\"id\":\"note-file\"}]}".getBytes(StandardCharsets.UTF_8));});
        assertEquals(1,api.listNotes("placeholder").length());assertEquals(1,api.downloadNotes("placeholder","note-file").getJSONArray("notes").length());api.uploadNotes("placeholder",document);api.uploadNotes("placeholder",document);assertFalse(uploads.get(0).contains("must-not-upload"));assertTrue(uploads.get(0).contains("android-notes-"));assertTrue(uploads.get(0).contains("appDataFolder"));assertNotEquals(uploads.get(0),uploads.get(1));
    }
    @Test public void credentialsAndInlineImagesAreRejectedBeforeUpload()throws Exception{
        NoteProtocolTest fixture=new NoteProtocolTest();for(String text:new String[]{"sk-placeholder-credential-key","data:image/png;base64,private"}){JSONObject doc=fixture.doc(fixture.row("a",text,"device-a",10));DriveApi api=new DriveApi((method,url,token,type,body)->{fail("No sensitive upload");return null;});try{api.uploadNotes("placeholder",doc);fail();}catch(IllegalArgumentException expected){}}
    }
}
