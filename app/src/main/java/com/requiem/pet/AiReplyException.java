package com.requiem.pet;

import java.io.IOException;

/** Typed output failures; authentication and transport errors must never trigger a format retry. */
public final class AiReplyException extends IOException {
    public enum Kind { EMPTY, STRUCTURE, LIMIT, THINKING }
    public final Kind kind;
    public final String partialReply;
    public AiReplyException(Kind kind, String message) { this(kind,message,""); }
    public AiReplyException(Kind kind, String message,String partialReply) { super(message); this.kind = kind; this.partialReply=partialReply; }
    public boolean formatRetryAllowed() { return kind != Kind.THINKING; }
}
