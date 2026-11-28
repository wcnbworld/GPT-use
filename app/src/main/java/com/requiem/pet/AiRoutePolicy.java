package com.requiem.pet;

/** Typed/voice text remains daily chat; only images in together-watch use the visual profile. */
final class AiRoutePolicy {
    static boolean singleShot(boolean attached,boolean together,boolean available){return attached&&!together&&available;}
    static boolean watch(boolean together,boolean image){return together&&image;}
    static boolean requiresProjection(boolean image,boolean camera,boolean shared,boolean quick){return image&&!camera&&!shared&&!quick;}
    static java.util.Map<String,Object> migrate(java.util.Map<String,?> daily){
        java.util.Map<String,Object> result=new java.util.HashMap<>();
        for(java.util.Map.Entry<String,?> item:daily.entrySet()){
            String name=item.getKey();if(name.equals("endpoint")||name.equals("model")||name.equals("imageSupport")||name.startsWith("secret:")||name.startsWith("iv:"))result.put(name,item.getValue());
        }
        return result;
    }
}
