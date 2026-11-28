package com.requiem.pet;
import org.junit.Test;
import org.json.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.junit.Assert.*;
public class DriveApiTest {
    @Test public void MockDriveUsesSharedAppDataQueryAndCreatesIndependentWhitelistFiles()throws Exception{
        List<String> paths=new ArrayList<>(),uploads=new ArrayList<>();JSONObject desktop=new CloudProtocolTest().example();
        DriveApi api=new DriveApi((method,url,token,type,body)->{assertEquals("access-placeholder",token);paths.add(url);
            if(method.equals("POST")){uploads.add(new String(body,StandardCharsets.UTF_8));return new DriveApi.Response(200,"{\"id\":\"android-file\",\"name\":\"backup.json\"}".getBytes(StandardCharsets.UTF_8));}
            if(url.contains("alt=media"))return new DriveApi.Response(200,desktop.toString().getBytes(StandardCharsets.UTF_8));
            return new DriveApi.Response(200,"{\"files\":[{\"id\":\"desktop-file\",\"name\":\"desktop-any.json\",\"createdTime\":\"2026-10-14T10:00:00Z\"}]}".getBytes(StandardCharsets.UTF_8));});
        assertEquals("desktop-any.json",api.list("access-placeholder").getJSONObject(0).getString("name"));
        assertEquals("desktop-example",api.download("access-placeholder","desktop-file").getString("device"));
        JSONObject android=new CloudProtocolTest().empty();android.getJSONObject("memory").put("messages",desktop.getJSONObject("memory").getJSONArray("messages"));android.put("client_secret","must-not-upload").put("screenshot","must-not-upload");api.upload("access-placeholder",android);api.upload("access-placeholder",android);
        String query=java.net.URLDecoder.decode(paths.get(0),"UTF-8");assertTrue(query.contains("spaces=appDataFolder"));assertTrue(query.contains(DriveApi.QUERY));assertTrue(query.contains("orderBy=createdTime desc"));assertTrue(query.contains("pageSize=20"));assertFalse(query.contains("android-pet"));
        assertFalse(uploads.get(0).contains("must-not-upload"));assertTrue(uploads.get(0).contains("\"parents\":[\"appDataFolder\"]"));assertTrue(uploads.get(0).contains("requiem-backup-v1"));assertNotEquals(uploads.get(0),uploads.get(1));
        // Mock Windows producer -> Android downloader; Android upload JSON -> the same shared decoder.
        String body=uploads.get(0);String marker="Content-Type: application/json; charset=UTF-8\r\n\r\n";int jsonStart=body.indexOf(marker,body.indexOf(marker)+marker.length())+marker.length();int jsonEnd=body.lastIndexOf("\r\n--");
        JSONObject readByDesktopContract=CloudProtocol.parse(body.substring(jsonStart,jsonEnd).getBytes(StandardCharsets.UTF_8));assertEquals("android-test",readByDesktopContract.getString("device"));
    }
    @Test public void LargeJsonUsesIndependentResumableCreateAndOnlyGoogleUploadHosts()throws Exception{
        JSONObject large=new CloudProtocolTest().example();large.getJSONObject("memory").getJSONArray("messages").getJSONObject(0).put("content","a".repeat(6*1024*1024));
        List<String> methods=new ArrayList<>();DriveApi api=new DriveApi((method,url,token,type,body)->{
            methods.add(method);
            if(method.equals("POST")){assertTrue(url.contains("uploadType=resumable"));assertTrue(new String(body,StandardCharsets.UTF_8).contains("appDataFolder"));return new DriveApi.Response(200,new byte[0],"https://www.googleapis.com/upload/drive/v3/files?upload_id=placeholder");}
            assertEquals("PUT",method);try{assertEquals(6*1024*1024,CloudProtocol.parse(body).getJSONObject("memory").getJSONArray("messages").getJSONObject(0).getString("content").length());}catch(Exception invalid){throw new java.io.IOException(invalid);}return new DriveApi.Response(200,"{\"id\":\"large-file\"}".getBytes(StandardCharsets.UTF_8));
        });assertEquals("large-file",api.upload("access-placeholder",large).getString("id"));assertEquals(Arrays.asList("POST","PUT"),methods);
        DriveApi malicious=new DriveApi((method,url,token,type,body)->{assertEquals("POST",method);return new DriveApi.Response(200,new byte[0],"https://untrusted.test/upload/drive/v3/files");});
        try{malicious.upload("access-placeholder",large);fail();}catch(IllegalArgumentException expected){}
    }
    @Test public void CredentialOrImageTextIsRejectedWithoutMutatingMessagesOrSendingRequest()throws Exception{
        for(String privateText:new String[]{"sk-test-placeholder-credential","ya29.test-placeholder-credential","data:image/png;base64,private-image"}){
            JSONObject document=new CloudProtocolTest().example();document.getJSONObject("memory").getJSONArray("messages").getJSONObject(0).put("content",privateText);String before=document.toString();
            DriveApi api=new DriveApi((method,url,token,type,body)->{fail("Private content must not reach transport");return null;});
            try{api.upload("access-placeholder",document);fail();}catch(IllegalArgumentException expected){}assertEquals(before,document.toString());
        }
    }
    @Test public void Structured403ReasonsAndTokenExpiryAreDistinct()throws Exception{
        for(String reason:new String[]{"accessNotConfigured","insufficientPermissions","rateLimitExceeded","other"}){
            DriveApi.Response response=new DriveApi.Response(403,("{\"error\":{\"errors\":[{\"reason\":\""+reason+"\"}],\"message\":\"private-token\"}}").getBytes(StandardCharsets.UTF_8));
            try{DriveApi.check(response);fail();}catch(DriveApi.Failure error){assertFalse(error.getMessage().contains("private"));if(reason.equals("other"))assertFalse(error.getMessage().contains("未启用"));if(reason.equals("insufficientPermissions"))assertTrue(error.expired);}
        }
        try{DriveApi.check(new DriveApi.Response(401,new byte[0]));fail();}catch(DriveApi.Failure error){assertTrue(error.expired);}
    }
}
