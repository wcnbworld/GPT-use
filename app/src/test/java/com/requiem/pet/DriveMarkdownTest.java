package com.requiem.pet;
import org.junit.Test;
import org.json.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.junit.Assert.*;
public class DriveMarkdownTest {
 JSONObject file(String id,String name,String time){return JsonData.object("id",id,"name",name,"mimeType","text/markdown","createdTime","2026-01-01T00:00:00Z","modifiedTime",time,"version",String.valueOf((DriveMarkdown.time(time)-1767225600000L)/1000+1),"size","50");}
 JSONObject note(String text,String time)throws Exception{return DriveMarkdown.note(file("file-a","阅读.MD",time),"生活",text.getBytes(StandardCharsets.UTF_8));}
 JSONObject doc(JSONObject... rows)throws Exception{return new NoteProtocolTest().doc(rows);}
 @Test public void unchangedSourceIsIdempotentAcrossSnapshotsAndLocalEdits()throws Exception{
  JSONObject original=note("# 阅读\n正文","2026-11-03T01:00:00Z");JSONObject local=NoteProtocol.copy(original);local.put("text","# 阅读\n手机补充");NoteProtocol.touch(local,"phone",1793678400000L);
  JSONObject merged=NoteProtocol.merge(doc(local),doc(original));assertEquals(1,merged.getJSONArray("notes").length());assertEquals(local.getString("text"),merged.getJSONArray("notes").getJSONObject(0).getString("text"));
  for(int i=0;i<3;i++)merged=NoteProtocol.merge(merged,doc(original));assertEquals(1,merged.getJSONArray("notes").length());
 }
 @Test public void sourceUpdateReplacesOldImportAndConcurrentEditKeepsBoth()throws Exception{
  JSONObject old=note("# 阅读\n旧文","2026-11-03T01:00:00Z"),latest=note("# 阅读\n新版","2026-11-03T03:00:00Z");
  JSONArray rows=NoteProtocol.merge(doc(old),doc(latest)).getJSONArray("notes");assertEquals(1,rows.length());assertEquals(latest.getString("text"),rows.getJSONObject(0).getString("text"));
  JSONObject local=NoteProtocol.copy(old);local.put("text","手机修改");NoteProtocol.touch(local,"phone",1793678400000L);
  JSONObject merged=NoteProtocol.merge(doc(local),doc(latest));assertEquals(2,merged.getJSONArray("notes").length());assertEquals(2,NoteProtocol.merge(merged,doc(latest)).getJSONArray("notes").length());
 }
 @Test public void localDeletionDoesNotReimportUnchangedMarkdown()throws Exception{
  JSONObject source=note("原文","2026-11-03T01:00:00Z"),deleted=NoteProtocol.copy(source);deleted.put("deleted",true).put("text","");NoteProtocol.touch(deleted,"phone",1793678400000L);
  JSONArray result=NoteProtocol.merge(doc(deleted),doc(source)).getJSONArray("notes");assertEquals(1,result.length());assertTrue(result.getJSONObject(0).getBoolean("deleted"));
 }
 @Test public void filenameRenameAndDuplicateNamesUseDriveIdentity()throws Exception{
  JSONObject a=DriveMarkdown.note(file("a","同名.md","2026-11-03T01:00:00Z"),"",new byte[0]),b=DriveMarkdown.note(file("b","同名.md","2026-11-03T01:00:00Z"),"",new byte[0]);assertNotEquals(a.getString("id"),b.getString("id"));
  JSONObject renamed=DriveMarkdown.note(file("a","改名.md","2026-11-03T02:00:00Z"),"子目录",new byte[0]);assertEquals(a.getString("id"),renamed.getString("id"));assertEquals("改名",renamed.getString("text"));
 }
 @Test public void utf8BomLineEndingsAndSafetyLimits()throws Exception{
  assertEquals("# 阅读\n正文\n",note("\uFEFF# 阅读\r\n正文\r","2026-11-03T01:00:00Z").getString("text"));
  for(byte[] bytes:new byte[][]{new byte[]{(byte)0xc3,0x28},new byte[DriveMarkdown.MAX_FILE_BYTES+1],("# "+"字".repeat(20000)).getBytes(StandardCharsets.UTF_8)})try{DriveMarkdown.note(file("a","a.md","2026-11-03T01:00:00Z"),"",bytes);fail();}catch(IllegalArgumentException expected){}
  JSONObject bad=file("a","a.md","2026-11-03T01:00:00Z");bad.put("md5Checksum","wrong");try{DriveMarkdown.note(bad,"",new byte[0]);fail();}catch(IllegalArgumentException expected){}
 }
 @Test public void treePaginationOnlyDownloadsMarkdownAndPreservesFolders()throws Exception{
  List<String> calls=new ArrayList<>();DriveApi api=new DriveApi((method,url,token,type,body)->{String decoded=java.net.URLDecoder.decode(url,"UTF-8");calls.add(decoded);JSONObject response;
   if(decoded.contains("alt=media"))return new DriveApi.Response(200,"# 正文".getBytes(StandardCharsets.UTF_8));
   if(decoded.contains("'sub' in parents"))response=JsonData.object("files",new JSONArray().put(file("nested-md","嵌套.md","2026-11-03T01:00:00Z")));
   else if(decoded.contains("pageToken=second"))response=JsonData.object("files",new JSONArray().put(file("root-md","根目录.md","2026-11-03T01:00:00Z")));
   else {assertTrue(decoded.contains("'chosen' in parents"));response=JsonData.object("files",new JSONArray().put(JsonData.object("id","sub","name","阅读","mimeType",NoteFolder.MIME,"version","1")).put(JsonData.object("id","ignore","name","other.json","mimeType","application/json")).put(JsonData.object("id","shortcut","name","link.md","mimeType","application/vnd.google-apps.shortcut")),"nextPageToken","second");}
   return new DriveApi.Response(200,response.toString().getBytes(StandardCharsets.UTF_8));});
  JSONArray notes=api.markdownNotes("fake","chosen").getJSONArray("notes");assertEquals(2,notes.length());assertEquals("阅读",notes.getJSONObject(1).getString("folder"));assertEquals(5,calls.size());for(String call:calls)assertTrue(call.contains("/drive/v3/files"));
 }
 @Test public void incompleteOrRepeatingPagesFailInsteadOfPartialSuccess()throws Exception{
  for(boolean incomplete:new boolean[]{false,true}){DriveApi api=new DriveApi((a,b,c,d,e)->new DriveApi.Response(200,JsonData.object("files",new JSONArray(),"nextPageToken","again","incompleteSearch",incomplete).toString().getBytes(StandardCharsets.UTF_8)));try{api.markdownNotes("fake","chosen");fail();}catch(java.io.IOException expected){}}
 }
 @Test public void renamedParentWithUnchangedFileVersionCanMergeWithoutLosingNotes()throws Exception{
  JSONObject old=note("# 阅读\n正文","2026-11-03T01:00:00Z"),renamed=NoteProtocol.copy(old);old.getJSONObject("clock").put("drive-dir-parent",1);renamed.getJSONObject("clock").put("drive-dir-parent",2);renamed.put("folder","新目录");
  JSONArray result=NoteProtocol.merge(doc(old),doc(renamed)).getJSONArray("notes");assertEquals(1,result.length());assertEquals("新目录",result.getJSONObject(0).getString("folder"));
 }
 @Test public void invalidVersionAndOversizedMetadataStopBeforeDownload()throws Exception{
  try{DriveMarkdown.note(file("a","a.md","2026-11-03T01:00:00Z").put("version","0"),"",new byte[0]);fail();}catch(IllegalArgumentException expected){}
  JSONObject oversized=file("a","big.md","2026-11-03T01:00:00Z").put("size",String.valueOf(DriveMarkdown.MAX_FILE_BYTES+1));int[] calls={0};DriveApi api=new DriveApi((a,b,c,d,e)->{calls[0]++;return new DriveApi.Response(200,JsonData.object("files",new JSONArray().put(oversized)).toString().getBytes(StandardCharsets.UTF_8));});
  try{api.markdownNotes("fake","chosen");fail();}catch(IllegalArgumentException expected){}assertEquals(1,calls[0]);
 }
 @Test public void longMarkdownSplitsWithoutLosingUtf16OrParagraphs()throws Exception{
  String text="# 长文\n"+("段落内容😀".repeat(4000)+"\n").repeat(3);JSONObject source=file("long","长文.md","2026-11-03T01:00:00Z");
  JSONArray parts=DriveMarkdown.notes(source,"阅读",text.getBytes(StandardCharsets.UTF_8),new JSONArray());assertTrue(parts.length()>1);StringBuilder restored=new StringBuilder();
  for(int i=0;i<parts.length();i++){JSONObject row=parts.getJSONObject(i);String body=row.getString("text");assertTrue(body.length()<=NoteProtocol.MAX_TEXT);assertEquals("阅读",row.getString("folder"));String chunk=body.substring(body.indexOf('\n')+1);restored.append(chunk);assertFalse(Character.isHighSurrogate(chunk.charAt(chunk.length()-1)));assertFalse(Character.isLowSurrogate(chunk.charAt(0)));}
  assertEquals(text,restored.toString());assertEquals(DriveMarkdown.identity("long"),parts.getJSONObject(0).getString("id"));assertEquals(parts.toString(),DriveMarkdown.notes(source,"阅读",text.getBytes(StandardCharsets.UTF_8),parts).toString());
 }
 @Test public void shorteningSourceRetiresTrailingPartsAndDoesNotCreateRepeatCopies()throws Exception{
  JSONObject source=file("long","长文.md","2026-11-03T01:00:00Z");JSONArray parts=DriveMarkdown.notes(source,"",("# 长文\n"+"字".repeat(60000)).getBytes(StandardCharsets.UTF_8),new JSONArray());
  JSONObject updated=file("long","长文.md","2026-11-03T03:00:00Z");JSONArray current=DriveMarkdown.notes(updated,"","# 短文".getBytes(StandardCharsets.UTF_8),parts);assertEquals(parts.length(),current.length());
  JSONObject merged=NoteProtocol.merge(NoteProtocol.document(parts),NoteProtocol.document(current));int visible=0;JSONArray rows=merged.getJSONArray("notes");for(int i=0;i<rows.length();i++)if(!rows.getJSONObject(i).getBoolean("deleted"))visible++;assertEquals(1,visible);
  assertEquals(rows.toString(),NoteProtocol.merge(merged,NoteProtocol.document(DriveMarkdown.notes(updated,"","# 短文".getBytes(StandardCharsets.UTF_8),rows))).getJSONArray("notes").toString());
 }
 @Test public void locallyEditedTrailingPartIsPreservedWhenSourceShrinks()throws Exception{
  JSONArray parts=DriveMarkdown.notes(file("long","长文.md","2026-11-03T01:00:00Z"),"",("# 长文\n"+"字".repeat(30000)).getBytes(StandardCharsets.UTF_8),new JSONArray());JSONObject last=parts.getJSONObject(parts.length()-1);last.put("text","用户在手机保留的补充");NoteProtocol.touch(last,"phone",1793678400000L);
  JSONArray shortened=DriveMarkdown.notes(file("long","长文.md","2026-11-03T03:00:00Z"),"","# 短文".getBytes(StandardCharsets.UTF_8),parts);
  JSONArray rows=NoteProtocol.merge(NoteProtocol.document(parts),NoteProtocol.document(shortened)).getJSONArray("notes");boolean found=false;for(int i=0;i<rows.length();i++)if(!rows.getJSONObject(i).getBoolean("deleted")&&rows.getJSONObject(i).getString("text").contains("用户在手机保留的补充"))found=true;assertTrue(found);
 }
 @Test public void treeImportAcceptsFormerlyOversizedFilesAndOtherNotesTogether()throws Exception{
  String text="# 长文\n"+"字".repeat(60000);byte[] content=text.getBytes(StandardCharsets.UTF_8);JSONObject longFile=file("long","长文.md","2026-11-03T01:00:00Z").put("size",String.valueOf(content.length));
  DriveApi api=new DriveApi((a,url,c,d,e)->new DriveApi.Response(200,url.contains("alt=media")?(url.contains("/long?")?content:"# 短文".getBytes(StandardCharsets.UTF_8)):JsonData.object("files",new JSONArray().put(longFile).put(file("short","短文.md","2026-11-03T01:00:00Z"))).toString().getBytes(StandardCharsets.UTF_8)));
  JSONArray rows=api.markdownNotes("fake","folder").getJSONArray("notes");assertTrue(rows.length()>2);boolean found=false;for(int i=0;i<rows.length();i++)if(rows.getJSONObject(i).getString("text").equals("# 短文"))found=true;assertTrue(found);
 }
 @Test public void readOnlyGrantIsSeparateAndRequiresRequestedScope(){CloudSession session=new CloudSession("a@example.test");int ticket=session.begin();assertFalse(session.grant(ticket,session.account(),"fake",Collections.singletonList(NoteFolder.SCOPE),DriveMarkdown.READ_SCOPE));assertTrue(session.grant(ticket,session.account(),"fake",Arrays.asList(NoteFolder.SCOPE,DriveMarkdown.READ_SCOPE),DriveMarkdown.READ_SCOPE));assertTrue(session.authorized(DriveMarkdown.READ_SCOPE));assertTrue(session.authorized(NoteFolder.SCOPE));assertFalse(session.authorized());session.logout();assertFalse(session.authorized(DriveMarkdown.READ_SCOPE));}
}
