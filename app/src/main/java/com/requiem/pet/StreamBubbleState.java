package com.requiem.pet;

/** Dismissing a progress/draft bubble hides previews, never the eventual result. Main-thread owned. */
final class StreamBubbleState {
    private int token=-1;
    private boolean dismissed,completed;
    boolean preview(int request){
        if(request<token)return false;
        if(request!=token){token=request;dismissed=false;completed=false;}
        return !dismissed&&!completed;
    }
    void dismiss(){dismissed=true;}
    boolean complete(int request){
        if(request<token)return false;
        token=request;completed=true;
        return true;
    }
}
