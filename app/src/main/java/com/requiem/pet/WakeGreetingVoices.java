package com.requiem.pet;
import java.util.*;
/** Prefer an installed offline Chinese voice; never select an unrelated language. */
final class WakeGreetingVoices {
    static final class Choice {
        final String name,language,country;final boolean network,installed;
        Choice(String name,String language,String country,boolean network,boolean installed){this.name=name;this.language=language;this.country=country;this.network=network;this.installed=installed;}
    }
    static String choose(List<Choice> voices,String current){
        Choice best=null;int score=-1;
        for(Choice v:voices){
            if(!v.installed||!"zh".equalsIgnoreCase(v.language))continue;
            int rank=(!v.network?100:0)+("CN".equalsIgnoreCase(v.country)?10:0)+(v.name.equals(current)?1:0);
            if(rank>score||rank==score&&best!=null&&v.name.compareTo(best.name)<0){best=v;score=rank;}
        }
        return best==null?"":best.name;
    }
}
