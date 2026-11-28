package com.requiem.pet;

import java.io.*;
import java.net.*;
import java.nio.charset.*;
import java.util.*;
import java.util.regex.*;

/** Best-effort public page excerpt: anonymous GET only, bounded body, checked hosts and redirects. */
final class SharedPageReader {
    static final int MAX_BYTES=1024*1024;
    interface Resolver{InetAddress[] resolve(String host)throws IOException;}
    interface Transport{Reply get(String url)throws IOException;}
    static final class Reply{final int status;final String type,location;final byte[] body;Reply(int status,String type,String location,byte[] body){this.status=status;this.type=type;this.location=location;this.body=body;}}
    static final class Result{final String text,notice;Result(String text,String notice){this.text=text;this.notice=notice;}}
    private final Resolver resolver;private final Transport transport;private volatile HttpURLConnection connection;private volatile boolean cancelled;
    SharedPageReader(){resolver=InetAddress::getAllByName;transport=this::network;}
    SharedPageReader(Resolver resolver,Transport transport){this.resolver=resolver;this.transport=transport;}
    void cancel(){cancelled=true;HttpURLConnection active=connection;if(active!=null)active.disconnect();}
    Result read(String url){
        if(url==null||url.isEmpty())return new Result("","本次没有读取网页");
        long deadline=System.nanoTime()+12000000000L;
        try{
            String current=url;
            for(int hop=0;hop<4;hop++){
                if(cancelled)throw new IOException("cancelled");if(System.nanoTime()>deadline)throw new IOException("timeout");
                if(!SharedAsk.validLink(current))throw new IOException("invalid link");
                URI uri=new URI(current);InetAddress[] addresses=resolver.resolve(uri.getHost());if(addresses.length==0)throw new IOException("unresolved");for(InetAddress address:addresses)if(!publicAddress(address))throw new IOException("private address");
                Reply response=transport.get(current);
                if(response.status>=300&&response.status<400){if(response.location==null)throw new IOException("redirect");URI next=uri.resolve(response.location);if("https".equalsIgnoreCase(uri.getScheme())&&!"https".equalsIgnoreCase(next.getScheme()))throw new IOException("downgrade");current=next.toString();continue;}
                if(response.status<200||response.status>=300)throw new IOException("page unavailable");
                if(response.body.length>MAX_BYTES)throw new IOException("large");String type=response.type==null?"":response.type.toLowerCase(Locale.ROOT);if(!type.startsWith("text/html")&&!type.startsWith("text/plain")&&!type.startsWith("application/xhtml+xml"))throw new IOException("not text");
                Charset charset=StandardCharsets.UTF_8;Matcher encoding=Pattern.compile("charset=[\\\"']?([a-zA-Z0-9_-]+)").matcher(type);if(encoding.find())try{charset=Charset.forName(encoding.group(1));}catch(Exception ignored){}
                String text=new String(response.body,charset);if(!type.startsWith("text/plain"))text=extract(text);text=text.trim();if(text.length()<40)throw new IOException("login or dynamic page");
                boolean clipped=text.length()>10000;if(clipped){int end=10000;if(Character.isHighSurrogate(text.charAt(end-1)))end--;text=text.substring(0,end);}
                return new Result(text,clipped?"已匿名读取公开网页，仅提供前10000字摘录":"已匿名读取公开网页文字；可能包含导航等内容，不代表完整原文");
            }
        }catch(Exception unavailable){/* No URL, credentials or response body is logged or included in the error. */}
        return new Result("",cancelled?"已取消网页读取":"未能读取公开正文，可能需登录、使用App或由脚本加载；只能根据分享信息回答");
    }
    static boolean publicAddress(InetAddress address){
        if(address.isAnyLocalAddress()||address.isLoopbackAddress()||address.isLinkLocalAddress()||address.isSiteLocalAddress()||address.isMulticastAddress())return false;
        byte[] a=address.getAddress();if(a.length==16)return (a[0]&0xfe)!=0xfc;
        int x=a[0]&255,y=a[1]&255;return x!=0&&x<224&&!(x==100&&y>=64&&y<=127)&&!(x==198&&(y==18||y==19));
    }
    static String extract(String html){
        String lower=html.toLowerCase(Locale.ROOT);StringBuilder plain=new StringBuilder();int at=0;
        while(at<html.length()){
            if(html.charAt(at)!='<'){plain.append(html.charAt(at++));continue;}
            if(lower.startsWith("<!--",at)){int end=lower.indexOf("-->",at+4);if(end<0)break;at=end+3;continue;}
            int close=html.indexOf('>',at+1);if(close<0)break;int begin=at+1;if(begin<close&&html.charAt(begin)=='/')begin++;
            while(begin<close&&Character.isWhitespace(html.charAt(begin)))begin++;int end=begin;while(end<close&&Character.isLetterOrDigit(html.charAt(end)))end++;
            String tag=lower.substring(begin,end);
            if((tag.equals("script")||tag.equals("style")||tag.equals("noscript")||tag.equals("svg"))&&html.charAt(at+1)!='/'){
                int closing=lower.indexOf("</"+tag,close+1);if(closing<0)break;int finish=html.indexOf('>',closing+2);if(finish<0)break;at=finish+1;plain.append(' ');continue;
            }
            if(tag.equals("p")||tag.equals("div")||tag.equals("br")||tag.equals("li")||tag.matches("h[1-6]")||tag.equals("section")||tag.equals("article")||tag.equals("tr")||tag.equals("blockquote"))plain.append('\n');else plain.append(' ');
            at=close+1;
        }
        String text=plain.toString();
        text=text.replace("&nbsp;"," ").replace("&lt;","<").replace("&gt;",">").replace("&quot;","\"").replace("&#39;","'").replace("&amp;","&");
        return text.replaceAll("[ \\t\\x0B\\f\\r]+"," ").replaceAll(" *\\n *","\n").replaceAll("\\n{3,}","\n\n").trim();
    }
    static boolean matchesDns(String hostname,String name){
        if(hostname==null||name==null)return false;String host=hostname.toLowerCase(Locale.ROOT),dns=name.toLowerCase(Locale.ROOT);
        if(dns.indexOf('*')<0)return host.equals(dns);
        if(!dns.startsWith("*.")||dns.indexOf('*',1)>=0)return false;
        String suffix=dns.substring(1);if(suffix.substring(1).indexOf('.')<0||!host.endsWith(suffix))return false;
        String label=host.substring(0,host.length()-suffix.length());return !label.isEmpty()&&label.indexOf('.')<0;
    }
    private static boolean verifiedDnsName(String hostname,javax.net.ssl.SSLSession session){
        // The platform TLS factory validates the certificate chain; verify its SAN against the
        // original domain rather than the pinned IP used by HttpURLConnection.
        try{java.security.cert.Certificate[] chain=session.getPeerCertificates();if(chain.length==0||!(chain[0] instanceof java.security.cert.X509Certificate))return false;java.util.Collection<java.util.List<?>> names=((java.security.cert.X509Certificate)chain[0]).getSubjectAlternativeNames();if(names==null)return false;for(java.util.List<?> name:names)if(name.size()>=2&&Integer.valueOf(2).equals(name.get(0))&&name.get(1) instanceof String&&matchesDns(hostname,(String)name.get(1)))return true;}catch(Exception invalid){}return false;
    }
    private static final class OriginalHostTls extends javax.net.ssl.SSLSocketFactory{
        private final javax.net.ssl.SSLSocketFactory delegate=(javax.net.ssl.SSLSocketFactory)javax.net.ssl.SSLSocketFactory.getDefault();private final String hostname;
        OriginalHostTls(String hostname){this.hostname=hostname;}
        @Override public String[] getDefaultCipherSuites(){return delegate.getDefaultCipherSuites();}
        @Override public String[] getSupportedCipherSuites(){return delegate.getSupportedCipherSuites();}
        @Override public Socket createSocket()throws IOException{return delegate.createSocket();}
        @Override public Socket createSocket(Socket socket,String host,int port,boolean autoClose)throws IOException{return delegate.createSocket(socket,hostname,port,autoClose);}
        @Override public Socket createSocket(String host,int port)throws IOException{return delegate.createSocket(host,port);}
        @Override public Socket createSocket(String host,int port,InetAddress local,int localPort)throws IOException{return delegate.createSocket(host,port,local,localPort);}
        @Override public Socket createSocket(InetAddress host,int port)throws IOException{return delegate.createSocket(host,port);}
        @Override public Socket createSocket(InetAddress host,int port,InetAddress local,int localPort)throws IOException{return delegate.createSocket(host,port,local,localPort);}
    }
    private Reply network(String url)throws IOException{
        if(cancelled)throw new IOException("cancelled");
        URI original;try{original=new URI(url);}catch(Exception invalid){throw new IOException("invalid URL");}
        InetAddress[] resolved=resolver.resolve(original.getHost());if(resolved.length==0)throw new IOException("unresolved");for(InetAddress address:resolved)if(!publicAddress(address))throw new IOException("private address");
        String address=resolved[0].getHostAddress();if(address.contains(":"))address="["+address+"]";
        int port=original.getPort()<0?("https".equalsIgnoreCase(original.getScheme())?443:80):original.getPort();
        String path=original.getRawPath();if(path==null||path.isEmpty())path="/";
        // Pin the validated address for the connection, so a second DNS answer cannot redirect to a LAN host.
        URL target=new URL(original.getScheme()+"://"+address+":"+port+path+(original.getRawQuery()==null?"":"?"+original.getRawQuery()));
        HttpURLConnection active=(HttpURLConnection)target.openConnection();connection=active;
        active.setRequestProperty("Host",original.getHost()+(original.getPort()<0?"":":"+port));
        if(active instanceof javax.net.ssl.HttpsURLConnection){javax.net.ssl.HttpsURLConnection secure=(javax.net.ssl.HttpsURLConnection)active;String hostname=original.getHost();secure.setSSLSocketFactory(new OriginalHostTls(hostname));secure.setHostnameVerifier((ignored,session)->verifiedDnsName(hostname,session));}
        try{active.setInstanceFollowRedirects(false);active.setConnectTimeout(4000);active.setReadTimeout(4000);active.setRequestMethod("GET");active.setRequestProperty("Accept","text/html,text/plain;q=0.9");active.setRequestProperty("Accept-Encoding","identity");active.setRequestProperty("User-Agent","PetSharedAsk/1.0");
            int status=active.getResponseCode();if(status<200||status>=300)return new Reply(status,active.getContentType(),active.getHeaderField("Location"),new byte[0]);
            if(active.getContentLengthLong()>MAX_BYTES)throw new IOException("large");ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            try(InputStream raw=active.getInputStream();InputStream input="gzip".equalsIgnoreCase(active.getContentEncoding())?new java.util.zip.GZIPInputStream(raw):raw){byte[] block=new byte[8192];int n;while((n=input.read(block))!=-1){if(cancelled||bytes.size()+n>MAX_BYTES)throw new IOException("cancelled or large");bytes.write(block,0,n);}}
            return new Reply(status,active.getContentType(),null,bytes.toByteArray());
        }finally{active.disconnect();if(connection==active)connection=null;}
    }
}
