package com.requiem.pet;
import org.junit.Test;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;
public class SharedPageReaderTest {
    private InetAddress[] publicIp()throws java.io.IOException{return new InetAddress[]{InetAddress.getByAddress(new byte[]{93,(byte)184,(byte)216,34})};}
    @Test public void extractsBoundedAnonymousPageAndStripsScripts(){
        SharedPageReader reader=new SharedPageReader(host->publicIp(),url->new SharedPageReader.Reply(200,"text/html; charset=UTF-8",null,("<html><script>private-script</script><style>css</style><article><h1>标题</h1><p>"+"正文内容".repeat(20)+"</p></article></html>").getBytes(StandardCharsets.UTF_8)));
        SharedPageReader.Result result=reader.read("https://example.org/article");assertTrue(result.text.contains("正文内容"));assertFalse(result.text.contains("private-script"));assertFalse(result.text.contains("css"));assertTrue(result.notice.contains("读取"));
    }
    @Test public void rejectsPrivateDnsAndRedirectsWithoutRequestingPrivateContent()throws Exception{
        AtomicInteger requests=new AtomicInteger();SharedPageReader reader=new SharedPageReader(host->new InetAddress[]{InetAddress.getByName("127.0.0.1")},url->{requests.incrementAndGet();return null;});assertEquals("",reader.read("https://example.org/a").text);assertEquals(0,requests.get());
        SharedPageReader redirect=new SharedPageReader(host->publicIp(),url->{requests.incrementAndGet();return new SharedPageReader.Reply(302,"text/html","http://127.0.0.1/private",new byte[0]);});assertEquals("",redirect.read("https://example.org/a").text);assertEquals(1,requests.get());
    }
    @Test public void noLinkOrCancellationDoesNotFetch(){AtomicInteger n=new AtomicInteger();SharedPageReader reader=new SharedPageReader(host->publicIp(),url->{n.incrementAndGet();return null;});assertEquals("",reader.read("").text);reader.cancel();assertEquals("",reader.read("https://example.org").text);assertEquals(0,n.get());}
    @Test public void failureAndNonTextNeverInventArticleContent(){for(int code:new int[]{401,403,404,500}){SharedPageReader reader=new SharedPageReader(host->publicIp(),url->new SharedPageReader.Reply(code,"text/html",null,"private response".getBytes(StandardCharsets.UTF_8)));SharedPageReader.Result result=reader.read("https://example.org");assertEquals("",result.text);assertFalse(result.notice.contains("private response"));}SharedPageReader binary=new SharedPageReader(host->publicIp(),url->new SharedPageReader.Reply(200,"image/jpeg",null,new byte[10]));assertEquals("",binary.read("https://example.org").text);}
    @Test public void lengthLimitsAreExplicitAndDoNotSplitSurrogates(){String body="正文".repeat(6000);SharedPageReader reader=new SharedPageReader(host->publicIp(),url->new SharedPageReader.Reply(200,"text/plain",null,body.getBytes(StandardCharsets.UTF_8)));SharedPageReader.Result result=reader.read("https://example.org");assertEquals(10000,result.text.length());assertTrue(result.notice.contains("10000"));SharedPageReader large=new SharedPageReader(host->publicIp(),url->new SharedPageReader.Reply(200,"text/plain",null,new byte[SharedPageReader.MAX_BYTES+1]));assertEquals("",large.read("https://example.org").text);}
    @Test public void certificateDnsNamesUseStrictOneLabelWildcards(){
        assertTrue(SharedPageReader.matchesDns("www.example.org","*.example.org"));assertTrue(SharedPageReader.matchesDns("EXAMPLE.org","example.org"));
        for(String host:new String[]{"example.org","a.b.example.org","example.org.attacker.test"})assertFalse(host,SharedPageReader.matchesDns(host,"*.example.org"));
        assertFalse(SharedPageReader.matchesDns("example.org","*.org"));assertFalse(SharedPageReader.matchesDns("evil.example.org","*example.org"));
    }
    @Test(timeout=1000) public void malformedScriptSequencesDoNotCauseQuadraticScanning(){String html="<p>安全正文</p>"+"<script>".repeat(30000);assertEquals("安全正文",SharedPageReader.extract(html));}
    @Test public void reservedAddressesAreNotPublic()throws Exception{for(String ip:new String[]{"127.0.0.1","10.0.0.1","192.168.1.1","172.16.1.1","169.254.169.254","100.64.0.1","198.18.0.1","0.0.0.0","::1","fc00::1","fe80::1"})assertFalse(ip,SharedPageReader.publicAddress(InetAddress.getByName(ip)));assertTrue(SharedPageReader.publicAddress(publicIp()[0]));}
}
