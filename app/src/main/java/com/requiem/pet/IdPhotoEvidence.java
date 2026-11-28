package com.requiem.pet;

/** Text-layout evidence for likely PRC resident ID photos. Not identity or authenticity verification. */
final class IdPhotoEvidence {
    static boolean likely(String text){
        String t=text==null?"":text.replaceAll("\\s","");
        boolean title=t.contains("居民身份证");
        boolean numberField=t.contains("公民身份号码")||t.contains("公民身份证号码");
        int fields=0;for(String k:new String[]{"姓名","性别","民族","出生","住址"})if(t.contains(k))fields++;
        boolean back=title&&(t.contains("签发机关")||t.contains("有效期限"));
        return back||numberField&&fields>=3;
    }
}
