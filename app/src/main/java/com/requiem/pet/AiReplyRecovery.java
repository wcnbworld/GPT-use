package com.requiem.pet;

import java.io.IOException;

/** At most one fallback for an unusable memory envelope or an opted-in empty manual reply. */
public final class AiReplyRecovery {
    public interface Source { String send(boolean structured) throws Exception; }
    public static final class Result {
        public final AiTurn turn;
        public final String notice;
        Result(AiTurn turn, String notice) { this.turn = turn; this.notice = notice; }
    }
    public static Result fetch(boolean structured, Source source) throws Exception {
        return fetch(structured,false,source);
    }
    public static Result fetch(boolean structured,boolean retryEmpty,Source source) throws Exception {
        try { return new Result(AiTurn.parse(source.send(structured), structured), ""); }
        catch (AiReplyException first) {
            if(!first.partialReply.isEmpty()){
                try{return new Result(AiTurn.parse(first.partialReply,structured),first.getMessage());}
                catch(AiReplyException incompleteEnvelope){ /* One existing plain-format fallback below. */ }
            }
            if ((!structured&&!(retryEmpty&&first.kind==AiReplyException.Kind.EMPTY)) || !first.formatRetryAllowed()) throw first;
            try {
                return new Result(AiTurn.parse(source.send(false), false), structured?"本轮已改用普通回复，未自动整理新记忆。":"本轮空回复后已自动重试一次。");
            } catch (AiReplyException second) {
                if(!second.partialReply.isEmpty())return new Result(AiTurn.parse(second.partialReply,false),second.getMessage());
                throw new IOException((structured?"记忆格式和普通回复均未成功：":"自动重试后仍未收到有效回复：") + second.getMessage());
            }
        }
    }
}
